package org.justnoone.jme.passengers.sim;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** People walking into each other get past each other. */
class SteeringTest {

    private static final double SPEED = 0.1;

    private static final class Person {
        double x, z, dirX, dirZ;
        final double goalX, goalZ;
        final long seed;

        Person(double x, double z, double goalX, double goalZ, long seed) {
            this.x = x;
            this.z = z;
            this.goalX = goalX;
            this.goalZ = goalZ;
            this.seed = seed;
            aim();
        }

        void aim() {
            final double dx = goalX - x;
            final double dz = goalZ - z;
            final double d = Math.max(1.0E-6, Math.sqrt(dx * dx + dz * dz));
            dirX = dx / d;
            dirZ = dz / d;
        }

        boolean arrived() {
            return Math.abs(goalX - x) < 0.5;
        }

        double[] step(Person o) {
            final Steering.Other other = new Steering.Other();
            other.offsetX = o.x - x;
            other.offsetZ = o.z - z;
            other.dirX = o.dirX;
            other.dirZ = o.dirZ;
            other.speed = SPEED;
            other.moving = true;
            other.walking = !o.arrived();
            other.seed = o.seed;
            final double[] out = {1, 0, 0};
            Steering.avoid(out, seed, dirX, dirZ, 0.6, false, 1.8, SPEED, other);
            double vx = dirX + out[1];
            double vz = dirZ + out[2];
            final double size = Math.max(1, Math.sqrt(vx * vx + vz * vz));
            return new double[]{vx / size * out[0] * SPEED, vz / size * out[0] * SPEED};
        }
    }

    private static void bothArrive(Person a, Person b) {
        for (int tick = 0; tick < 600; tick++) {
            a.aim();
            b.aim();
            final double[] stepA = a.step(b);
            final double[] stepB = b.step(a);
            if (!a.arrived()) {
                a.x += stepA[0];
                a.z += stepA[1];
            }
            if (!b.arrived()) {
                b.x += stepB[0];
                b.z += stepB[1];
            }
            if (a.arrived() && b.arrived()) {
                return;
            }
        }
        assertTrue(false, "Stuck at " + a.x + "/" + a.z + " and " + b.x + "/" + b.z);
    }

    @Test
    void faceToFaceTheyPass() {
        for (long seed = 0; seed < 4; seed++) {
            bothArrive(new Person(0, 0, 10, 0, seed), new Person(10, 0, 0, 0, seed + 1));
            bothArrive(new Person(0, 0, 10, 0.1, seed), new Person(10, 0.1, 0, 0, seed + 7));
        }
    }

    @Test
    void insideEachOtherTheyComeApart() {
        bothArrive(new Person(5, 0, 10, 0, 1), new Person(5, 0, 0, 0, 2));
        bothArrive(new Person(5, 0, 10, 0, 1), new Person(5, 0, 10, 0, 2));
        bothArrive(new Person(5, 0, 10, 0, 2), new Person(5.1, 0, 0, 0, 1));
    }
}
