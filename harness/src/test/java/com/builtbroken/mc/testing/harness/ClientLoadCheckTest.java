package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.builtbroken.mc.testing.harness.thrift.ScreenBounds;
import com.builtbroken.mc.testing.harness.thrift.ScreenElement;
import com.builtbroken.mc.testing.harness.thrift.ScreenElementType;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import net.minecraft.client.gui.IGuiEventListener;
import net.minecraft.client.gui.widget.Widget;
import net.minecraft.client.gui.screen.Screen;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Client screen UI items")
class ClientLoadCheckTest
{
	@Test
	void refusesCreativeTabReadsFromAnotherScreen()
	{
		final HarnessRefusal refusal = assertThrows(HarnessRefusal.class,
				() -> ClientLoadCheck.creativeTabs(mock(Screen.class)));

		assertEquals(harnessConstants.ERROR_SCREEN_NOT_CREATIVE, refusal.getError().getKey(),
				"A creative tab read must report a stable refusal when another screen is active");
	}

	@Test
	@DisplayName("reports widget state and leaves unsupported listener details unset")
	void reportsWidgetStateAndUnknownListenerDetails()
	{
		// Arrange
		final Widget enabledWidget = mock(Widget.class);
		enabledWidget.x = 12;
		enabledWidget.y = 24;
		enabledWidget.active = true;
		enabledWidget.visible = true;
		when(enabledWidget.getWidth()).thenReturn(80);
		when(enabledWidget.getHeight()).thenReturn(20);

		final Widget disabledWidget = mock(Widget.class);
		disabledWidget.x = -5;
		disabledWidget.y = 5;
		disabledWidget.active = false;
		disabledWidget.visible = false;
		when(disabledWidget.getWidth()).thenReturn(6);
		when(disabledWidget.getHeight()).thenReturn(8);

		final IGuiEventListener listener = mock(IGuiEventListener.class);

		// Act
		final List<ScreenElement> items = ClientLoadCheck
				.screenUIItems(Arrays.asList(enabledWidget, disabledWidget, listener));

		// Assert
		assertEquals(
				Arrays.asList(new ScreenElement().setClassName(enabledWidget.getClass().getName())
						.setType(ScreenElementType.WIDGET).setEnabled(true).setVisible(true).setClickable(true)
						.setBounds(new ScreenBounds().setStartX(12).setStartY(24).setEndX(92).setEndY(44))
						.setProperties(Collections.emptyMap()),
						new ScreenElement().setClassName(disabledWidget.getClass().getName())
								.setType(ScreenElementType.WIDGET).setEnabled(false).setVisible(false)
								.setClickable(false)
								.setBounds(new ScreenBounds().setStartX(-5).setStartY(5).setEndX(1).setEndY(13))
								.setProperties(Collections.emptyMap()),
						new ScreenElement().setClassName(listener.getClass().getName())
								.setType(ScreenElementType.COMPONENT).setProperties(Collections.emptyMap())),
				items, "Widget geometry and state must be reported without inventing unknown listener values");
	}
}
