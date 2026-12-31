package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.builtbroken.mc.testing.harness.thrift.HarnessError;
import com.builtbroken.mc.testing.harness.thrift.MouseButtonAction;
import com.builtbroken.mc.testing.harness.thrift.MouseButtonResult;
import com.builtbroken.mc.testing.harness.thrift.MouseButtonTarget;
import com.builtbroken.mc.testing.harness.thrift.MousePosition;
import com.builtbroken.mc.testing.harness.thrift.MouseTargetType;
import com.builtbroken.mc.testing.harness.thrift.ScreenBounds;
import com.builtbroken.mc.testing.harness.thrift.ScreenElement;
import com.builtbroken.mc.testing.harness.thrift.ScreenElementType;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

@DisplayName("Client mouse button handling")
class ClientMouseButtonTest
{
	private static final String PRESSED = "0:down";
	private static final String RELEASED = "0:up";
	private static final String WIDGET_CLASS = "net.minecraft.client.gui.widget.button.Button";

	private FakeSurface surface;

	@BeforeEach
	void setUp()
	{
		surface = new FakeSurface();
	}

	@Test
	@DisplayName("reports the position sampled for a press")
	void reportsSampledPositionForPress() throws Exception
	{
		// Act
		final MouseButtonResult result = ClientMouseCheck.performTransition(surface, 0, MouseButtonAction.PRESS, null);

		// Assert
		assertEquals(surface.sampledPosition, result.getPosition(),
				"The result must carry the position sampled for the press");
	}

	@Test
	@DisplayName("reports whether the cursor is grabbed")
	void reportsGrabbedCursor() throws Exception
	{
		// Arrange
		surface.grabbed = true;

		// Act
		final MouseButtonResult result = ClientMouseCheck.performTransition(surface, 0, MouseButtonAction.PRESS, null);

		// Assert
		assertTrue(result.isCursorGrabbed(), "The result must flag a grabbed cursor");
	}

	@Test
	@DisplayName("presses when the cursor is where it was expected")
	void pressesAtExpectedPosition() throws Exception
	{
		// Act
		ClientMouseCheck.performTransition(surface, 0, MouseButtonAction.PRESS, position(10, 20));

		// Assert
		assertEquals(Arrays.asList(PRESSED), surface.events, "A matching position must not block the press");
	}

	@Test
	@DisplayName("accepts a cursor exactly one GUI pixel away")
	void acceptsOnePixelDrift()
	{
		assertTrue(ClientMouseCheck.withinTolerance(position(11, 19), position(10, 20)),
				"One GUI-scaled pixel on each axis is within tolerance");
	}

	@Test
	@DisplayName("rejects a cursor more than one GUI pixel away")
	void rejectsMoreThanOnePixelDrift()
	{
		assertFalse(ClientMouseCheck.withinTolerance(position(11.01, 20), position(10, 20)),
				"More than one GUI-scaled pixel must not be accepted");
	}

	@Test
	@DisplayName("reports expected and actual positions when a press is refused")
	void reportsMismatch()
	{
		// Act
		final HarnessRefusal thrown = thrownBy(HarnessRefusal.class,
				() -> ClientMouseCheck.performTransition(surface, 0, MouseButtonAction.PRESS, position(50, 60)));

		// Assert
		assertEquals(mismatch(position(50, 60), position(10, 20), false), thrown.getError(),
				"A refused press must report where the cursor was expected and where it was");
	}

	@Test
	@DisplayName("does not press when the position does not match")
	void doesNotPressOnMismatch()
	{
		// Act
		final HarnessRefusal thrown = thrownBy(HarnessRefusal.class,
				() -> ClientMouseCheck.performTransition(surface, 0, MouseButtonAction.PRESS, position(50, 60)));

		// Assert
		assertEquals(Arrays.asList(harnessConstants.ERROR_INPUT_POSITION_MISMATCH, Collections.emptyList()),
				Arrays.asList(thrown.getError().getKey(), surface.events),
				"A press refused for its position must never reach Minecraft");
	}

	@Test
	@DisplayName("releases even when the cursor is not at the expected position")
	void releaseIgnoresExpectedPosition() throws Exception
	{
		// Act
		ClientMouseCheck.performTransition(surface, 0, MouseButtonAction.RELEASE, position(50, 60));

		// Assert
		assertEquals(Arrays.asList(RELEASED), surface.events,
				"A release must always be dispatched so a held button can be cleared");
	}

	@Test
	@DisplayName("rejects a non-finite expected position")
	void rejectsNonFiniteExpectedPosition()
	{
		final HarnessRefusal refusal = thrownBy(HarnessRefusal.class,
				() -> ClientMouseCheck.performTransition(surface, 0, MouseButtonAction.PRESS, position(Double.NaN, 0)));
		assertEquals(harnessConstants.ERROR_REQUEST_INVALID, refusal.getError().getKey(),
				"A non-finite expected position is an invalid request");
	}

	@Test
	@DisplayName("rejects an expected position while the cursor is grabbed")
	void rejectsExpectedPositionWhileGrabbed()
	{
		// Arrange
		surface.grabbed = true;

		// Act
		final HarnessRefusal thrown = thrownBy(HarnessRefusal.class,
				() -> ClientMouseCheck.performTransition(surface, 0, MouseButtonAction.PRESS, position(10, 20)));

		// Assert
		assertEquals(mismatch(position(10, 20), position(10, 20), true), thrown.getError(),
				"A grabbed cursor cannot honour an expected position, even a matching one");
	}

	@Test
	@DisplayName("does not press when an expected position cannot be honoured")
	void doesNotPressWhileGrabbedWithExpectedPosition()
	{
		// Arrange
		surface.grabbed = true;

		// Act
		final HarnessRefusal thrown = thrownBy(HarnessRefusal.class,
				() -> ClientMouseCheck.performTransition(surface, 0, MouseButtonAction.PRESS, position(10, 20)));

		// Assert
		assertEquals(Arrays.asList(harnessConstants.ERROR_INPUT_POSITION_MISMATCH, Collections.emptyList()),
				Arrays.asList(thrown.getError().getKey(), surface.events),
				"A press rejected for its position must never reach Minecraft");
	}

	@Test
	@DisplayName("presses while the cursor is grabbed when no position is expected")
	void pressesWhileGrabbedWithoutExpectedPosition() throws Exception
	{
		// Arrange
		surface.grabbed = true;

		// Act
		ClientMouseCheck.performTransition(surface, 0, MouseButtonAction.PRESS, null);

		// Assert
		assertEquals(Arrays.asList(PRESSED), surface.events, "Gameplay presses need no position guard");
	}

	@Test
	@DisplayName("includes the observed target for a press")
	void includesTargetForPress() throws Exception
	{
		// Arrange
		surface.observedTarget = new MouseButtonTarget().setType(MouseTargetType.ENTITY).setIdentifier("minecraft:cow");

		// Act
		final MouseButtonResult result = ClientMouseCheck.performTransition(surface, 0, MouseButtonAction.PRESS, null);

		// Assert
		assertEquals(surface.observedTarget, result.getTarget(),
				"A press must report the target the client could identify");
	}

	@Test
	@DisplayName("leaves the target unset for a release")
	void leavesTargetUnsetForRelease() throws Exception
	{
		// Arrange
		surface.observedTarget = new MouseButtonTarget().setType(MouseTargetType.ENTITY).setIdentifier("minecraft:cow");

		// Act
		final MouseButtonResult result = ClientMouseCheck.performTransition(surface, 0, MouseButtonAction.RELEASE,
				null);

		// Assert
		assertFalse(result.isSetTarget(), "A release does not describe a target");
	}

	@Test
	@DisplayName("leaves the target unset when it cannot be identified")
	void leavesTargetUnsetWhenUnknown() throws Exception
	{
		// Act
		final MouseButtonResult result = ClientMouseCheck.performTransition(surface, 0, MouseButtonAction.PRESS, null);

		// Assert
		assertFalse(result.isSetTarget(), "Unknown targets must stay unset");
	}

	@Test
	@DisplayName("clicks as a press followed by a release")
	void clickPressesThenReleases() throws Exception
	{
		// Act
		ClientMouseCheck.performClick(surface, 0, null);

		// Assert
		assertEquals(Arrays.asList(PRESSED, RELEASED), surface.events, "A click must be a press then a release");
	}

	@Test
	@DisplayName("reports the press position and target for a click")
	void clickReportsPressResult() throws Exception
	{
		// Arrange
		surface.observedTarget = new MouseButtonTarget().setType(MouseTargetType.BLOCK)
				.setIdentifier("minecraft:stone");

		// Act
		final MouseButtonResult result = ClientMouseCheck.performClick(surface, 0, null);

		// Assert
		assertEquals(new MouseButtonResult().setPosition(position(10, 20)).setTarget(surface.observedTarget), result,
				"A click result describes its press");
	}

	@Test
	@DisplayName("does not click when the position does not match")
	void clickDoesNothingOnMismatch()
	{
		// Act
		final HarnessRefusal thrown = thrownBy(HarnessRefusal.class,
				() -> ClientMouseCheck.performClick(surface, 0, position(50, 60)));

		// Assert
		assertEquals(Arrays.asList(harnessConstants.ERROR_INPUT_POSITION_MISMATCH, Collections.emptyList()),
				Arrays.asList(thrown.getError().getKey(), surface.events),
				"A click refused for its position must neither press nor release");
	}

	@Test
	@DisplayName("releases after a press that failed")
	void clickReleasesAfterPressFailure()
	{
		// Arrange
		surface.pressFailure = new IllegalStateException("press failed");

		// Act
		thrownBy(IllegalStateException.class, () -> ClientMouseCheck.performClick(surface, 0, null));

		// Assert
		assertEquals(Arrays.asList(RELEASED), surface.events, "The release must be attempted even if the press failed");
	}

	@Test
	@DisplayName("reports the press failure when it is the only one")
	void clickReportsPressFailure()
	{
		// Arrange
		surface.pressFailure = new IllegalStateException("press failed");

		// Act
		final IllegalStateException thrown = thrownBy(IllegalStateException.class,
				() -> ClientMouseCheck.performClick(surface, 0, null));

		// Assert
		assertSame(surface.pressFailure, thrown, "The original press failure must be reported");
	}

	@Test
	@DisplayName("keeps a failed release as suppressed on the press failure")
	void clickSuppressesReleaseFailure()
	{
		// Arrange
		surface.pressFailure = new IllegalStateException("press failed");
		surface.releaseFailure = new IllegalStateException("release failed");

		// Act
		final IllegalStateException thrown = thrownBy(IllegalStateException.class,
				() -> ClientMouseCheck.performClick(surface, 0, null));

		// Assert
		assertEquals(Arrays.asList(surface.releaseFailure), Arrays.asList(thrown.getSuppressed()),
				"A release failure must not mask the press failure");
	}

	@Test
	@DisplayName("reports a release failure after a successful press")
	void clickReportsReleaseFailure()
	{
		// Arrange
		surface.releaseFailure = new IllegalStateException("release failed");

		// Act
		final IllegalStateException thrown = thrownBy(IllegalStateException.class,
				() -> ClientMouseCheck.performClick(surface, 0, null));

		// Assert
		assertSame(surface.releaseFailure, thrown, "A failed release must not be hidden");
	}

	@Test
	@DisplayName("finds the widget under the cursor")
	void findsWidgetUnderCursor()
	{
		// Act
		final MouseButtonTarget target = ClientMouseCheck.screenTarget(Arrays.asList(widget(0, 0, 100, 20, true)),
				position(10, 10));

		// Assert
		assertEquals(new MouseButtonTarget().setType(MouseTargetType.SCREEN_ELEMENT).setIdentifier(WIDGET_CLASS),
				target, "A widget containing the cursor must be reported by class name");
	}

	@Test
	@DisplayName("finds no widget outside every bound")
	void findsNoWidgetOutsideBounds()
	{
		assertNull(ClientMouseCheck.screenTarget(Arrays.asList(widget(0, 0, 100, 20, true)), position(10, 30)),
				"A cursor outside every widget must leave the target unset");
	}

	@Test
	@DisplayName("treats a widget's end edge as outside it")
	void endEdgeIsExclusive()
	{
		assertNull(ClientMouseCheck.screenTarget(Arrays.asList(widget(0, 0, 100, 20, true)), position(100, 10)),
				"Bounds end coordinates are exclusive");
	}

	@Test
	@DisplayName("ignores widgets that are not visible")
	void ignoresInvisibleWidgets()
	{
		assertNull(ClientMouseCheck.screenTarget(Arrays.asList(widget(0, 0, 100, 20, false)), position(10, 10)),
				"A hidden widget cannot be under the cursor");
	}

	@Test
	@DisplayName("ignores elements without bounds")
	void ignoresElementsWithoutBounds()
	{
		// Arrange
		final ScreenElement component = new ScreenElement().setClassName("Component")
				.setType(ScreenElementType.COMPONENT);

		// Act
		final MouseButtonTarget target = ClientMouseCheck.screenTarget(Arrays.asList(component), position(10, 10));

		// Assert
		assertNull(target, "Only elements with bounds can be matched to the cursor");
	}

	@Test
	@DisplayName("prefers the element drawn last when widgets overlap")
	void prefersTopmostWidget()
	{
		// Arrange
		final List<ScreenElement> elements = Arrays.asList(widget(0, 0, 100, 20, true).setClassName("Below"),
				widget(0, 0, 100, 20, true).setClassName("Above"));

		// Act
		final MouseButtonTarget target = ClientMouseCheck.screenTarget(elements, position(10, 10));

		// Assert
		assertEquals("Above", target.getIdentifier(), "The element drawn last is on top");
	}

	@Test
	@DisplayName("finds no widget on an empty screen")
	void findsNoWidgetOnEmptyScreen()
	{
		assertNull(ClientMouseCheck.screenTarget(Collections.<ScreenElement>emptyList(), position(10, 10)),
				"No elements means no target");
	}

	private static <T extends Exception> T thrownBy(Class<T> type, Executable call)
	{
		return assertThrows(type, call, "The call must fail with " + type.getSimpleName());
	}

	private static HarnessError mismatch(MousePosition expected, MousePosition actual, boolean cursorGrabbed)
	{
		final Map<String, String> details = new HashMap<>();
		details.put("expectedX", String.valueOf(expected.getX()));
		details.put("expectedY", String.valueOf(expected.getY()));
		details.put("actualX", String.valueOf(actual.getX()));
		details.put("actualY", String.valueOf(actual.getY()));
		details.put("cursorGrabbed", String.valueOf(cursorGrabbed));
		return HarnessErrors.error(harnessConstants.ERROR_INPUT_POSITION_MISMATCH, null, details);
	}

	private static MousePosition position(double x, double y)
	{
		return new MousePosition().setX(x).setY(y);
	}

	private static ScreenElement widget(int startX, int startY, int endX, int endY, boolean visible)
	{
		return new ScreenElement().setClassName(WIDGET_CLASS).setType(ScreenElementType.WIDGET).setVisible(visible)
				.setEnabled(true)
				.setBounds(new ScreenBounds().setStartX(startX).setStartY(startY).setEndX(endX).setEndY(endY));
	}

	private static class FakeSurface implements ClientMouseCheck.MouseSurface
	{
		private final MousePosition sampledPosition = new MousePosition().setX(10).setY(20);
		private final List<String> events = new ArrayList<>();
		private boolean grabbed;
		private MouseButtonTarget observedTarget;
		private RuntimeException pressFailure;
		private RuntimeException releaseFailure;

		@Override
		public MousePosition position()
		{
			return sampledPosition;
		}

		@Override
		public boolean cursorGrabbed()
		{
			return grabbed;
		}

		@Override
		public MouseButtonTarget target(MousePosition sampled, boolean cursorGrabbed)
		{
			return observedTarget;
		}

		@Override
		public void dispatch(int button, boolean pressed)
		{
			final RuntimeException failure = pressed ? pressFailure : releaseFailure;
			if (failure != null)
			{
				throw failure;
			}
			events.add(button + (pressed ? ":down" : ":up"));
		}
	}
}
