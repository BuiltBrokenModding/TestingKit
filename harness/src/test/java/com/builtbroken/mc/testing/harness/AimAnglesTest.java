package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import com.builtbroken.mc.testing.harness.thrift.Vec3d;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@DisplayName("Aim angles")
class AimAnglesTest
{
	@ParameterizedTest(name = "({0}, {1}, {2}) is yaw {3}, pitch {4}")
	@CsvSource(
	{"0, 0, 5, 0, 0", "-5, 0, 0, 90, 0", "5, 0, 0, -90, 0", "0, 5, 5, 0, -45", "0, -5, 5, 0, 45",
			"0, -5, 0, -90, 90"})
	@DisplayName("looks towards a point in Minecraft degrees")
	void looksTowardsThePoint(double x, double y, double z, double yaw, double pitch)
	{
		// Act
		final AimAngles angles = AimAngles.towards(new Vec3d(0, 0, 0), new Vec3d(x, y, z));

		// Assert
		assertArrayEquals(new double[]
		{yaw, pitch}, new double[]
		{angles.getYaw(), angles.getPitch()}, 1.0E-6, "Angles must point at the target");
	}
}
