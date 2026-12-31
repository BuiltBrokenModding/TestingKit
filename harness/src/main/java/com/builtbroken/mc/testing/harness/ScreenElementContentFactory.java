package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.ScreenElementContent;
import com.builtbroken.mc.testing.harness.thrift.ScreenElementEntry;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;
import net.minecraft.client.gui.IGuiEventListener;
import net.minecraft.client.gui.screen.WorldSelectionList;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.gui.widget.button.AbstractButton;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.storage.WorldSummary;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Reads the current content of the screen elements it knows about. Client-only,
 * and only to be used on the client thread.
 */
final class ScreenElementContentFactory
{
	private static final Logger LOGGER = LogManager.getLogger(ScreenElementContentFactory.class);

	// Must not start with "/", as command inputs format commands differently
	private static final String FORMATTER_PROBE = "testkit probe";

	private final Function<TextFieldWidget, BiFunction<String, Integer, String>> formatterReader;
	private final Function<WorldSelectionList.Entry, WorldSummary> summaryReader;

	ScreenElementContentFactory()
	{
		// SRG names of TextFieldWidget.textFormatter and the list entry's WorldSummary
		this(field -> ObfuscationReflectionHelper.getPrivateValue(TextFieldWidget.class, field, "field_195613_A"),
				entry -> ObfuscationReflectionHelper.getPrivateValue(WorldSelectionList.Entry.class, entry,
						"field_214451_d"));
	}

	ScreenElementContentFactory(Function<TextFieldWidget, BiFunction<String, Integer, String>> formatterReader,
			Function<WorldSelectionList.Entry, WorldSummary> summaryReader)
	{
		this.formatterReader = formatterReader;
		this.summaryReader = summaryReader;
	}

	/**
	 * @return the element's content, or null when it is unsupported, withheld or
	 *         cannot be read
	 */
	ScreenElementContent create(IGuiEventListener element)
	{
		try
		{
			if (element instanceof AbstractButton)
			{
				return new ScreenElementContent().setText(((AbstractButton) element).getMessage());
			}
			if (element instanceof TextFieldWidget)
			{
				return textFieldContent((TextFieldWidget) element);
			}
			if (element instanceof WorldSelectionList)
			{
				return worldListContent((WorldSelectionList) element);
			}
		} catch (RuntimeException e)
		{
			if (LOGGER.isWarnEnabled())
			{
				LOGGER.warn("Unable to read the content of {}", element.getClass().getName(), e);
			}
		}
		return null;
	}

	/**
	 * Only Minecraft's own text field is read, as a subclass may hide its input by
	 * other means than the formatter.
	 */
	private ScreenElementContent textFieldContent(TextFieldWidget field)
	{
		if (field.getClass() != TextFieldWidget.class)
		{
			return null;
		}
		final String formatted = formatterReader.apply(field).apply(FORMATTER_PROBE, 0);
		if (!FORMATTER_PROBE.equals(TextFormatting.getTextWithoutFormattingCodes(formatted)))
		{
			return null;
		}
		return new ScreenElementContent().setText(field.getText());
	}

	// The entries belong to the screen, and the highlighted one is that same
	// instance
	@SuppressWarnings(
	{"PMD.CloseResource", "PMD.CompareObjectsWithEquals"})
	private ScreenElementContent worldListContent(WorldSelectionList list)
	{
		final List<ScreenElementEntry> entries = new ArrayList<>();
		for (WorldSelectionList.Entry entry : list.children())
		{
			final WorldSummary summary = summaryReader.apply(entry);
			final String folderName = summary.getFileName();
			final String displayName = summary.getDisplayName();
			entries.add(new ScreenElementEntry().setId(folderName)
					.setLabel(displayName.trim().isEmpty() ? folderName : displayName)
					.setSelected(entry == list.getSelected()));
		}
		return new ScreenElementContent().setEntries(entries);
	}
}
