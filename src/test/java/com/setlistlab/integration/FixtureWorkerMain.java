package com.setlistlab.integration;

import com.setlistlab.contracts.UnresolvedReason;
import com.setlistlab.musicbrainz.*;
import com.setlistlab.worker.WorkerApplication;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.context.annotation.*;

/** Test-only process entry point: real worker/broker, explicitly synthetic metadata. */
public class FixtureWorkerMain {
    public static void main(String[] args) {
        SpringApplication app = new SpringApplication(WorkerApplication.class,Fixtures.class);
        app.setAdditionalProfiles("worker"); app.setWebApplicationType(WebApplicationType.NONE); app.run(args);
    }
    @Configuration(proxyBeanMethods=false)
    static class Fixtures {
        @Bean @Primary TrackCatalog fixtureCatalog() {
            return (title,artist) -> switch (title) {
                case "Opener" -> CatalogResolution.resolved(260000);
                case "Middle one", "Middle two" -> CatalogResolution.resolved(240000);
                case "Cut me" -> CatalogResolution.resolved(170000);
                case "Equal" -> CatalogResolution.resolved(240000);
                case "Estimate" -> CatalogResolution.estimated(1000);
                case "Slow" -> {
                    try { Thread.sleep(2000); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                    yield CatalogResolution.resolved(1000);
                }
                case "Ambiguous" -> CatalogResolution.unresolved(UnresolvedReason.AMBIGUOUS);
                case "Missing" -> CatalogResolution.unresolved(UnresolvedReason.MISSING_DURATION);
                case "Outage" -> CatalogResolution.unresolved(UnresolvedReason.LOOKUP_UNAVAILABLE);
                default -> CatalogResolution.unresolved(UnresolvedReason.NO_MATCH);
            };
        }
    }
}
