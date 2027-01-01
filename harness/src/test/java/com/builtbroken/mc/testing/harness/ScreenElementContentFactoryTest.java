package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import com.builtbroken.mc.testing.harness.thrift.ScreenElementContent;
import com.builtbroken.mc.testing.harness.thrift.ScreenElementEntry;
import java.util.Arrays;
import java.util.Collections;
import java.util.function.BiFunction;
import net.minecraft.client.gui.IGuiEventListener;
import net.minecraft.client.gui.screen.WorldSelectionList;
import net.minecraft.client.gui.widget.AbstractSlider;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.gui.widget.button.Button;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.storage.WorldSummary;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("unit")
@DisplayName("Screen element content")
class ScreenElementContentFactoryTest
{
	private static final BiFunction<String, Integer, String> PLAIN = (text, offset) -> text;
	private static final String SECRET = "secret";
	private static final String FIRST_FOLDER = "New World";
	private static final String FIRST_NAME = "First world";
	private static final String SECOND_FOLDER = "New World (1)";

	private final WorldSelectionList list = mock(WorldSelectionList.class);
	private final WorldSelectionList.Entry first = mock(WorldSelectionList.Entry.class);
	private final WorldSelectionList.Entry second = mock(WorldSelectionList.Entry.class);
	private final WorldSummary firstSave = save(FIRST_FOLDER, FIRST_NAME);
	private final WorldSummary secondSave = save(SECOND_FOLDER, " ");

	@ParameterizedTest
	@ValueSource(strings =
	{"", "typed input"})
	@DisplayName("reports the text of an unmasked text field")
	void reportsTextFieldInput(String input)
	{
		// Act
		final ScreenElementContent content = textFactory(PLAIN).create(textField(input));

		// Assert
		assertEquals(new ScreenElementContent().setText(input), content, "Text field input must be reported");
	}

	@Test
	@DisplayName("reports text that is only colored by the formatter")
	void reportsColorFormattedText()
	{
		// Act
		final ScreenElementContent content = textFactory((text, offset) -> TextFormatting.RED + text)
				.create(textField("colored"));

		// Assert
		assertEquals(new ScreenElementContent().setText("colored"), content, "Color is not masking");
	}

	@Test
	@DisplayName("omits the text of a masked field")
	void omitsMaskedText()
	{
		// Act
		final ScreenElementContent content = textFactory((text, offset) -> text.replaceAll(".", "*"))
				.create(textField(SECRET));

		// Assert
		assertNull(content, "Masked input must not be exposed");
	}

	@Test
	@DisplayName("reports text from an unmasked text field subclass")
	void reportsSubclassText()
	{
		// Arrange - an extra interface makes Mockito generate a subclass
		final TextFieldWidget field = mock(TextFieldWidget.class, withSettings().extraInterfaces(Runnable.class));
		when(field.getText()).thenReturn("custom input");

		// Act
		final ScreenElementContent content = textFactory(PLAIN).create(field);

		// Assert
		assertEquals(new ScreenElementContent().setText("custom input"), content,
				"Unmasked subclass input must be reported");
	}

	@Test
	@DisplayName("omits masked text from a text field subclass")
	void omitsMaskedSubclassText()
	{
		// Arrange - an extra interface makes Mockito generate a subclass
		final TextFieldWidget field = mock(TextFieldWidget.class, withSettings().extraInterfaces(Runnable.class));
		when(field.getText()).thenReturn(SECRET);

		// Act
		final ScreenElementContent content = textFactory((text, offset) -> text.replaceAll(".", "*")).create(field);

		// Assert
		assertNull(content, "Masked subclass input must not be exposed");
	}

	@Test
	@DisplayName("omits text when the formatter fails")
	void omitsTextWhenTheFormatterFails()
	{
		// Act
		final ScreenElementContent content = textFactory((text, offset) -> unreadable()).create(textField(SECRET));

		// Assert
		assertNull(content, "Text must be withheld when masking cannot be ruled out");
	}

	@Test
	@DisplayName("omits text when the formatter cannot be read")
	void omitsTextWhenTheFormatterCannotBeRead()
	{
		// Act
		final ScreenElementContent content = new ScreenElementContentFactory(field -> unreadable(),
				entry -> unreadable()).create(textField(SECRET));

		// Assert
		assertNull(content, "Text must be withheld when masking cannot be ruled out");
	}

	@ParameterizedTest
	@ValueSource(strings =
	{"", "Done"})
	@DisplayName("reports a button label")
	void reportsButtonLabel(String label)
	{
		// Arrange
		final Button button = mock(Button.class);
		when(button.getMessage()).thenReturn(label);

		// Act
		final ScreenElementContent content = textFactory(PLAIN).create(button);

		// Assert
		assertEquals(new ScreenElementContent().setText(label), content, "Button label must be reported");
	}

	@Test
	@DisplayName("reports an abstract slider label and normalized value")
	void reportsSliderContent()
	{
		// Arrange
		final AbstractSlider slider = mock(AbstractSlider.class);
		when(slider.getMessage()).thenReturn("Master volume: 75%");

		// Act
		final ScreenElementContent content = new ScreenElementContentFactory(field -> PLAIN, entry -> unreadable(),
				element -> 0.75D).create(slider);

		// Assert
		assertEquals(new ScreenElementContent().setText("Master volume: 75%").setSliderValue(0.75D), content,
				"Slider text and normalized value must be reported");
	}

	@ParameterizedTest
	@ValueSource(classes =
	{IGuiEventListener.class})
	@DisplayName("is unset for unsupported elements")
	void leavesUnsupportedElementsUnset(Class<? extends IGuiEventListener> type)
	{
		// Act
		final ScreenElementContent content = textFactory(PLAIN).create(mock(type));

		// Assert
		assertNull(content, "Unsupported elements have no content");
	}

	@Test
	@DisplayName("reports every world in order with its selection and a label fallback")
	void reportsWorldEntries()
	{
		// Arrange
		when(list.children()).thenReturn(Arrays.asList(first, second));
		when(list.getSelected()).thenReturn(second);

		// Act
		final ScreenElementContent content = worldFactory().create(list);

		// Assert
		assertEquals(
				new ScreenElementContent().setEntries(Arrays.asList(
						new ScreenElementEntry().setId(FIRST_FOLDER).setLabel(FIRST_NAME).setSelected(false),
						new ScreenElementEntry().setId(SECOND_FOLDER).setLabel(SECOND_FOLDER).setSelected(true))),
				content, "Entries must follow list order, using the folder name for a blank display name");
	}

	@Test
	@DisplayName("marks no world as selected when nothing is highlighted")
	void reportsNoSelection()
	{
		// Arrange
		when(list.children()).thenReturn(Collections.singletonList(first));

		// Act
		final ScreenElementContent content = worldFactory().create(list);

		// Assert
		assertEquals(
				new ScreenElementContent().setEntries(Collections.singletonList(
						new ScreenElementEntry().setId(FIRST_FOLDER).setLabel(FIRST_NAME).setSelected(false))),
				content, "No entry must be selected");
	}

	@Test
	@DisplayName("reports an empty world list as empty entries")
	void reportsEmptyList()
	{
		// Arrange
		when(list.children()).thenReturn(Collections.emptyList());

		// Act
		final ScreenElementContent content = worldFactory().create(list);

		// Assert
		assertEquals(new ScreenElementContent().setEntries(Collections.emptyList()), content,
				"An empty list must differ from unset content");
	}

	@Test
	@DisplayName("is unset when a world save cannot be read")
	void leavesContentUnsetWhenASaveCannotBeRead()
	{
		// Arrange
		when(list.children()).thenReturn(Collections.singletonList(first));

		// Act
		final ScreenElementContent content = textFactory(PLAIN).create(list);

		// Assert
		assertNull(content, "A partial list must not be reported");
	}

	private static ScreenElementContentFactory textFactory(BiFunction<String, Integer, String> formatter)
	{
		return new ScreenElementContentFactory(field -> formatter, entry -> unreadable());
	}

	private ScreenElementContentFactory worldFactory()
	{
		return new ScreenElementContentFactory(field -> PLAIN, entry -> first.equals(entry) ? firstSave : secondSave);
	}

	private static WorldSummary save(String folderName, String displayName)
	{
		final WorldSummary summary = mock(WorldSummary.class);
		when(summary.getFileName()).thenReturn(folderName);
		when(summary.getDisplayName()).thenReturn(displayName);
		return summary;
	}

	private static TextFieldWidget textField(String text)
	{
		final TextFieldWidget field = mock(TextFieldWidget.class);
		when(field.getText()).thenReturn(text);
		return field;
	}

	private static <T> T unreadable()
	{
		throw new IllegalStateException("unreadable");
	}
}
