package io.freemytv.phone;

import android.content.Context;
import android.os.Build;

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
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * Finds the TV on the same Wi-Fi.
 *
 * <p>Cheap first: the last TV found is tried (it keeps its address), then every address this phone is on, then its
 * subnet scan with a short timeout. A scan of a /24 is about 254 sockets opened two at a time on 8 short-lived threads,
 * which is nothing on a low-end phone and never runs on the main thread.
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

    /** Asks ADB at that address and port to say who it is; the port when it answers, else 0. */
    static int adbPort(String host, int port) {
        for (int candidate : port > 0 ? new int[]{port} : Const.PORTS) {
            try (Socket s = new Socket()) {
                s.connect(new java.net.InetSocketAddress(host, candidate), 700);
                s.setSoTimeout(900);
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
     * Looks for a TV: the last one (when given), the phone itself, and then each subnet. Returns the first answer;
     * an empty list when there is none.
     */
    static List<Found> find(Context c, String lastHost, int lastPort, Progress progress) {
        List<Found> found = new ArrayList<>();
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
        if (progress != null) progress.say("Scanning " + subnets.get(0) + ".x for the TV…");
        int threads = Math.min(8, Math.max(2, Runtime.getRuntime().availableProcessors()));
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            Set<String> hosts = new LinkedHashSet<>();
            for (String subnet : subnets) for (int i = 1; i < 255; i++) hosts.add(subnet + "." + i);
            List<Callable<Found>> jobs = new ArrayList<>();
            for (String host : hosts) {
                jobs.add(() -> {
                    int answered = adbPort(host, 0);
                    return answered > 0 ? new Found(host, answered) : null;
                });
            }
            List<Future<Found>> answers = pool.invokeAll(jobs, 90, TimeUnit.SECONDS);
            for (Future<Found> f : answers) {
                try {
                    Found one = f.get();
                    if (one != null) found.add(one);
                } catch (Exception ignored) {
                    // cancelled or failed: not a TV
                }
            }
            // Phones and routers hold several ports; keep the first answer on a network, and all of them when >1 Tvs.
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            pool.shutdownNow();
        }
        if (found.isEmpty() && progress != null) {
            progress.say("No TV answered. Check that network debugging is on in the TV's settings.");
        }
        return found;
    }

    /** A short human name for this phone, so the TV's permission prompt isn't a mystery. */
    static String phoneName() {
        String model = Build.MODEL == null ? "phone" : Build.MODEL;
        return "Free My TV Phone (" + model + ")";
    }
}
