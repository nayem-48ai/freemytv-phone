package io.freemytv.phone;

import android.content.Context;
import android.os.SystemClock;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InterfaceAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Finds the TV on the same Wi-Fi.
 *
 * <p>Cheap first: the last TV found is tried (it keeps its address), then its subnet is asked in one quick wave. A
 * /24 that is up answers in about two seconds: 254 addresses, 24 short-lived probes, all started at once, a
 * quarter-second to connect and half a second to hear ADB's own header back. Ports that nobody listens on are
 * refused at once, so only the dead addresses cost the whole timeout.
 *
 * <p>Nothing here runs on the main thread, and nothing is kept after a scan: one list of candidates and one result.
 */
final class Discovery {
    /** One TV as a candidate: an address and the port that answered ADB. */
    static final class Found {
        final String host;
        final int port;

        Found(String host, int port) {
            this.host = host;
            this.port = port;
        }

        @Override public String toString() {
            return host + ":" + port;
        }
    }

    interface Progress {
        /** Called on the calling (background) thread with a short "what's happening". */
        void say(String what);
    }

    /** The whole scan's budget: a slow Wi-Fi still gets its answer, a lost one doesn't hang the screen. */
    private static final long BUDGET_MS = 45_000;
    private static final int CONNECT_MS = 350, ANSWER_MS = 600;
    /** How long the scan keeps looking for a second TV once one has answered. */
    private static final long AFTER_FIRST_MS = 2_500;

    private Discovery() {}

    /** The networks this phone is on, e.g. "192.168.0" — empty when it has no Wi-Fi address. */
    static List<String> subnets() {
        Set<String> out = new LinkedHashSet<>();
        try {
            for (NetworkInterface nif : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!nif.isUp() || nif.isLoopback()) continue;
                for (InterfaceAddress ia : nif.getInterfaceAddresses()) {
                    InetAddress a = ia.getAddress();
                    if (!(a instanceof Inet4Address)) continue;
                    String host = a.getHostAddress();
                    if (host == null || host.startsWith("127.")) continue;
                    int dot = host.lastIndexOf('.');
                    if (dot > 0) out.add(host.substring(0, dot));
                }
            }
        } catch (Exception ignored) {
            // a phone without network interfaces listed: the last address is all we have
        }
        return new ArrayList<>(out);
    }

    /** This phone's own addresses, so the scan doesn't knock on itself. */
    private static Set<String> own() {
        Set<String> out = new LinkedHashSet<>();
        try {
            for (NetworkInterface nif : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!nif.isUp() || nif.isLoopback()) continue;
                for (InterfaceAddress ia : nif.getInterfaceAddresses()) {
                    InetAddress a = ia.getAddress();
                    if (a instanceof Inet4Address) out.add(a.getHostAddress());
                }
            }
        } catch (Exception ignored) {
            // no interfaces: nothing to skip
        }
        return out;
    }

    /** Asks ADB at that address and port to say who it is; the port when it answers, else 0. */
    static int adbPort(String host, int port) {
        return probe(host, port, CONNECT_MS, ANSWER_MS);
    }

    private static int probe(String host, int port, int connectMs, int answerMs) {
        for (int candidate : port > 0 ? new int[]{port} : Const.PORTS) {
            try (Socket s = new Socket()) {
                s.connect(new java.net.InetSocketAddress(host, candidate), connectMs);
                s.setSoTimeout(answerMs);
                s.getOutputStream().write(Adb.hello());
                s.getOutputStream().flush();
                if (Adb.answered(s)) return candidate;
            } catch (Exception ignored) {
                // closed, slow or not ADB: try the next port
            }
        }
        return 0;
    }

    /** Whether the TV's ADB answers at that address (on its port, or one of the usual ones). */
    static boolean reachable(String host, int port) {
        return adbPort(host, port) > 0;
    }

    /**
     * Looks for a TV: the last one (when given), then each address of the phone's subnets at once. Returns what
     * answered — an empty list when nothing did.
     */
    static List<Found> find(Context c, String lastHost, int lastPort, Progress progress) {
        List<Found> found = Collections.synchronizedList(new ArrayList<>());
        if (lastHost != null && !lastHost.isEmpty()) {
            if (progress != null) progress.say("Checking the TV we used last time…");
            int answered = adbPort(lastHost, lastPort);
            if (answered > 0) {
                found.add(new Found(lastHost, answered));
                return found;
            }
        }
        List<String> subnets = subnets();
        if (subnets.isEmpty()) {
            if (progress != null) progress.say("This phone isn't on Wi-Fi. Join the TV's network and try again.");
            return found;
        }

        Set<String> skip = own();
        ConcurrentLinkedQueue<Found> queue = new ConcurrentLinkedQueue<>();
        for (String subnet : subnets) {
            for (int i = 1; i < 255; i++) {
                String host = subnet + "." + i;
                if (!skip.contains(host)) queue.add(new Found(host, 0));
            }
        }

        if (progress != null) progress.say("Scanning " + subnets.get(0) + ".x for the TV…");
        int threads = Math.min(24, Math.max(6, Runtime.getRuntime().availableProcessors() * 4));
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch done = new CountDownLatch(queue.size());
        AtomicBoolean stop = new AtomicBoolean(false);
        final long deadline = SystemClock.elapsedRealtime() + BUDGET_MS;
        final long[] firstAt = {0};
        final int port = lastPort > 0 ? lastPort : Const.DEFAULT_PORT;

        for (int i = 0; i < threads; i++) {
            pool.execute(() -> {
                for (Found f; (f = queue.poll()) != null; ) {
                    try {
                        if (stop.get() || SystemClock.elapsedRealtime() > deadline) continue;
                        int answered = probe(f.host, port, CONNECT_MS, ANSWER_MS);
                        if (answered > 0) {
                            found.add(new Found(f.host, answered));
                            synchronized (firstAt) {
                                if (firstAt[0] == 0) firstAt[0] = SystemClock.elapsedRealtime();
                            }
                        } else if (firstAt[0] > 0
                                && SystemClock.elapsedRealtime() - firstAt[0] > AFTER_FIRST_MS) {
                            stop.set(true);   // a TV answered and this one didn't: enough
                        }
                    } finally {
                        done.countDown();
                    }
                }
            });
        }
        try {
            // Stop the moment nothing is left, or at the budget, whichever comes first.
            while (done.getCount() > 0) {
                if (done.await(250, TimeUnit.MILLISECONDS)) break;
                if (SystemClock.elapsedRealtime() > deadline || stop.get()) break;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            stop.set(true);
            pool.shutdownNow();
        }

        if (found.isEmpty() && progress != null) {
            progress.say("No TV answered. Check that network debugging is on in the TV's settings.");
        }
        // The first answer is the TV most likely picked by the person; keep them all if several answered.
        return found;
    }

    /** A short human name for this phone, so the TV's permission prompt isn't a mystery. */
    static String phoneName() {
        String model = android.os.Build.MODEL;
        return model == null || model.isEmpty() ? "this phone" : model;
    }
}
