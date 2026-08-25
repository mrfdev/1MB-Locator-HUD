package dev.mrfdev.locatorhud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTimeout;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mrfdev.locatorhud.config.ColorPalette;
import java.time.Duration;
import java.util.Optional;
import org.junit.jupiter.api.Test;

final class RuntimeStateStressTest {
    private static final int ITERATIONS = 250_000;
    private static final TargetValueLinger.Selection ALL_TARGETS =
        new TargetValueLinger.Selection(true, true, true);

    @Test
    void longRunningTrackersRemainResponsiveAndResettableUnderChurn() {
        assertTimeout(Duration.ofSeconds(5), () -> {
            MovementSpeedTracker movement = new MovementSpeedTracker();
            HudSampleSchedule schedule = new HudSampleSchedule();
            TargetValueLinger linger = new TargetValueLinger();
            BiomeTransitionTracker transitions = new BiomeTransitionTracker();
            BiomeThemeController themes = new BiomeThemeController();
            double x = 0.0D;
            double y = 64.0D;
            double z = 0.0D;
            int biomeRefreshes = 0;
            int targetRefreshes = 0;

            for (int iteration = 0; iteration < ITERATIONS; iteration++) {
                x += 0.05D;
                y += (iteration & 1) == 0 ? 0.01D : -0.01D;
                z += (iteration & 1) == 0 ? 0.02D : -0.02D;
                if (iteration != 0 && iteration % 50_000 == 0) {
                    x += 100.0D;
                }
                double speed = movement.update(x, y, z);
                assertTrue(Double.isFinite(speed) && speed >= 0.0D);

                int targetSelection = (iteration / 3) & 7;
                HudSampleSchedule.Refresh refresh = schedule.advance(
                    true,
                    iteration / 20,
                    64,
                    iteration / 40,
                    targetSelection
                );
                if (refresh.biome()) {
                    biomeRefreshes++;
                }
                if (refresh.targets()) {
                    targetRefreshes++;
                }

                String targetId = "minecraft:stress_" + iteration;
                TargetDescriptor target = TargetDescriptor.apiOnly(targetId);
                CrosshairTargets visibleTargets = linger.advance(
                    true,
                    ALL_TARGETS,
                    Optional.of(new CrosshairTargets(target, target, target))
                );
                assertEquals(targetId, visibleTargets.block().apiAccurate());

                String biome = "Stress Biome " + (iteration & 63);
                transitions.advance(true, Optional.of(biome));
                HudPaletteColors colors = themes.advance(
                    true,
                    ColorPalette.OCEAN,
                    Optional.of(new BiomeThemeSample(
                        "minecraft:stress_" + (iteration & 7),
                        (float) (iteration & 3) / 2.0F,
                        (iteration & 15) == 0
                    ))
                );
                assertNotNull(colors);
            }

            assertTrue(biomeRefreshes > 0 && biomeRefreshes < ITERATIONS);
            assertTrue(targetRefreshes > 0 && targetRefreshes < ITERATIONS);

            movement.reset();
            assertEquals(0.0D, movement.update(0.0D, 64.0D, 0.0D));

            schedule.reset();
            HudSampleSchedule.Refresh firstRefresh = schedule.advance(true, 0, 64, 0, 7);
            assertTrue(firstRefresh.biome());
            assertTrue(firstRefresh.targets());

            linger.reset();
            CrosshairTargets cleared = linger.advance(
                true,
                ALL_TARGETS,
                Optional.of(CrosshairTargets.empty())
            );
            assertFalse(cleared.block().hasValue());
            assertFalse(cleared.fluid().hasValue());
            assertFalse(cleared.entity().hasValue());

            transitions.reset();
            assertTrue(transitions.advance(true, Optional.of("Plains")).isEmpty());

            themes.reset();
            assertEquals(
                ColorPalette.GOLD.colors(),
                themes.advance(false, ColorPalette.GOLD, Optional.empty())
            );
        });
    }
}
