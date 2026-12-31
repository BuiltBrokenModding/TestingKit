package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.builtbroken.mc.testing.harness.thrift.HarnessService;
import java.lang.reflect.Method;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Harness creative tabs endpoint")
class HarnessCreativeTabsTest
{
	@Test
	void getCreativeTabsReturnsItsTypedSnapshot()
	{
		// Act
		final Method method = assertDoesNotThrow(() -> HarnessService.Iface.class.getMethod("getCreativeTabs"));

		// Assert
		assertEquals("CreativeTabsInfo", method.getReturnType().getSimpleName(),
				"The creative tab endpoint must return a typed snapshot");
	}
}
