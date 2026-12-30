package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.Vec3d;
import lombok.Value;

/** Look angles in Minecraft degrees. */
@Value
class AimAngles
{
	double yaw;
	double pitch;

	/** @return the angles that look from {@code eye} at {@code target} */
	static AimAngles towards(Vec3d eye, Vec3d target)
	{
		final double x = target.getX() - eye.getX();
		// Positive pitch looks down, so this is measured from the target up to the eye
		final double drop = eye.getY() - target.getY();
		final double z = target.getZ() - eye.getZ();
		return new AimAngles(Math.toDegrees(Math.atan2(z, x)) - 90,
				Math.toDegrees(Math.atan2(drop, Math.sqrt(x * x + z * z))));
	}
}
