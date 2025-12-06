import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class AtcResilienceDemo {

    enum ServiceType {
        PRIMARY_RADAR,
        SECONDARY_RADAR,
        ADSB,
        MLAT,
        GNSS
    }

    static class SurveillanceService {
        private final String name;
        private final ServiceType type;
        private final int priority;
        private boolean up = true;
        private int failures = 0;

        public SurveillanceService(String name, ServiceType type, int priority) {
            this.name = name;
            this.type = type;
            this.priority = priority;
        }

        public String getName() {
            return name;
        }

        public ServiceType getType() {
            return type;
        }

        public int getPriority() {
            return priority;
        }

        public boolean isUp() {
            return up;
        }

        public int getFailures() {
            return failures;
        }

        public void fail() {
            if (up) {
                up = false;
                failures++;
                System.out.println("[ALERT] " + name + " FAILED");
            }
        }

        public void recover() {
            if (!up) {
                up = true;
                System.out.println("[INFO] " + name + " RECOVERED");
            }
        }
    }

    static class FusionEngine {
        private final List<SurveillanceService> services;
        private final MetricRegistry metrics;

        public FusionEngine(List<SurveillanceService> services, MetricRegistry metrics) {
            this.services = services;
            this.metrics = metrics;
        }

        public void processTick(int tick) {
            System.out.println("\n=== TICK " + tick + " ===");

            List<SurveillanceService> active = new ArrayList<>();
            boolean primaryUp = false;

            for (SurveillanceService s : services) {
                if (s.isUp()) {
                    active.add(s);
                    if (s.getType() == ServiceType.PRIMARY_RADAR)
                        primaryUp = true;
                }
            }

            if (!primaryUp) {
                System.out.println("[RECOGNITION] Primary radar DOWN");
                metrics.increment("primary_outage");
            } else {
                System.out.println("[RECOGNITION] Primary radar OK");
            }

            if (active.isEmpty()) {
                System.out.println("[RESISTANCE] No surveillance available");
                metrics.increment("procedural_only");
            } else {
                active.sort((a, b) -> Integer.compare(a.getPriority(), b.getPriority()));
                System.out.println("[RESISTANCE] Fusion using:");
                for (SurveillanceService s : active) {
                    System.out.println("  → " + s.getName());
                }
                metrics.increment("surveillance_ticks");
            }
        }
    }

    static class ChaosMonkey {
        private final List<SurveillanceService> services;
        private final Random random;
        private final MetricRegistry metrics;

        public ChaosMonkey(List<SurveillanceService> services, MetricRegistry metrics, long seed) {
            this.services = services;
            this.metrics = metrics;
            this.random = new Random(seed);
        }

        public void tick() {
            double r = random.nextDouble();

            if (r < 0.15) {
                List<SurveillanceService> upList = new ArrayList<>();
                for (SurveillanceService s : services)
                    if (s.isUp())
                        upList.add(s);
                if (!upList.isEmpty()) {
                    SurveillanceService v = upList.get(random.nextInt(upList.size()));
                    System.out.println("[CHAOS] Failing " + v.getName());
                    v.fail();
                    metrics.increment("failures");
                }
            }

            r = random.nextDouble();
            if (r < 0.20) {
                List<SurveillanceService> downList = new ArrayList<>();
                for (SurveillanceService s : services)
                    if (!s.isUp())
                        downList.add(s);
                if (!downList.isEmpty()) {
                    SurveillanceService v = downList.get(random.nextInt(downList.size()));
                    System.out.println("[RECOVERY] Restoring " + v.getName());
                    v.recover();
                    metrics.increment("recoveries");
                }
            }
        }
    }

    static class MetricRegistry {
        int failures = 0;
        int recoveries = 0;
        int surveillanceTicks = 0;
        int proceduralOnly = 0;
        int primaryOutage = 0;

        public void increment(String metric) {
            switch (metric) {
                case "failures":
                    failures++;
                    break;
                case "recoveries":
                    recoveries++;
                    break;
                case "surveillance_ticks":
                    surveillanceTicks++;
                    break;
                case "procedural_only":
                    proceduralOnly++;
                    break;
                case "primary_outage":
                    primaryOutage++;
                    break;
            }
        }

        public void summary() {
            System.out.println("\n===== METRICS =====");
            System.out.println("failures " + failures);
            System.out.println("recoveries " + recoveries);
            System.out.println("surveillance_ticks " + surveillanceTicks);
            System.out.println("procedural_only " + proceduralOnly);
            System.out.println("primary_outage " + primaryOutage);
            System.out.println("====================");
        }
    }

    public static void main(String[] args) {
        List<SurveillanceService> services = new ArrayList<>();
        services.add(new SurveillanceService("Primary Radar", ServiceType.PRIMARY_RADAR, 1));
        services.add(new SurveillanceService("Secondary Radar", ServiceType.SECONDARY_RADAR, 2));
        services.add(new SurveillanceService("ADS-B", ServiceType.ADSB, 3));
        services.add(new SurveillanceService("MLAT", ServiceType.MLAT, 4));
        services.add(new SurveillanceService("GNSS", ServiceType.GNSS, 5));

        MetricRegistry metrics = new MetricRegistry();
        FusionEngine fusion = new FusionEngine(services, metrics);
        ChaosMonkey chaos = new ChaosMonkey(services, metrics, System.currentTimeMillis());

        System.out.println("Starting GACA ATC Resilience Simulation...\n");

        int totalTicks = 20;

        for (int tick = 1; tick <= totalTicks; tick++) {
            chaos.tick();
            fusion.processTick(tick);

            if (tick == totalTicks - 2) {
                System.out.println("\n[REINSTATE] Restoring all services");
                for (SurveillanceService s : services)
                    s.recover();
            }

            try {
                Thread.sleep(250);
            } catch (Exception ignored) {
            }
        }

        metrics.summary();

        System.out.println("\n===== SERVICE REPORT =====");
        for (SurveillanceService s : services) {
            System.out.println(s.getName() + " – failures=" + s.getFailures() +
                    " state=" + (s.isUp() ? "UP" : "DOWN"));
        }
        System.out.println("===========================");
    }
}