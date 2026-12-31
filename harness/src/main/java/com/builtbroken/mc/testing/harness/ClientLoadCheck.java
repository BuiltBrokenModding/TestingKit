package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.CreativeTabInfo;
import com.builtbroken.mc.testing.harness.thrift.CreativeTabsInfo;
import com.builtbroken.mc.testing.harness.thrift.ScreenBounds;
import com.builtbroken.mc.testing.harness.thrift.ScreenElement;
import com.builtbroken.mc.testing.harness.thrift.ScreenElementType;
import com.builtbroken.mc.testing.harness.thrift.WorldSnapshot;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.IGuiEventListener;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.inventory.CreativeScreen;
import net.minecraft.client.gui.widget.Widget;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemGroup;
import net.minecraftforge.fml.client.gui.LoadingErrorScreen;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Client-only load checks. Must only be referenced on the physical client (e.g.
 * through {@code DistExecutor}).
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class ClientLoadCheck
{
	private static final Logger LOGGER = LogManager.getLogger(ClientLoadCheck.class);
	private static final ScreenElementContentFactory CONTENT_FACTORY = new ScreenElementContentFactory();

	/**
	 * @return true once the game's loading overlay has been dismissed
	 */
	static boolean isLoadingOverlayGone()
	{
		return Minecraft.getInstance().loadingGui == null;
	}

	/**
	 * {@code Minecraft.shutdown()} only clears a private flag, which is read
	 * reflectively. If that fails the game is not reported as shutting down, as
	 * that would be a guess.
	 *
	 * @return true once the client has been told to quit
	 */
	static boolean isShuttingDown()
	{
		try
		{
			// SRG name of Minecraft.running
			return Boolean.FALSE.equals(ObfuscationReflectionHelper.getPrivateValue(Minecraft.class,
					Minecraft.getInstance(), "field_71425_J"));
		} catch (RuntimeException e)
		{
			LOGGER.warn("Unable to read whether the client is shutting down", e);
			return false;
		}
	}

	/**
	 * @return true while the client hosts an integrated server, that is, while a
	 *         single-player world (which can be opened to LAN) is loaded
	 */
	static boolean isIntegratedServerRunning()
	{
		return Minecraft.getInstance().getIntegratedServer() != null;
	}

	static WorldSnapshot currentPlayerWorld()
	{
		return ClientMouseCheck.callOnClientThread(() ->
		{
			final Minecraft minecraft = Minecraft.getInstance();
			if (minecraft.player == null || minecraft.player.world == null)
			{
				return WorldSnapshotFactory.unloaded(null);
			}
			return WorldSnapshotFactory.fromWorld(minecraft.player.world);
		});
	}

	/**
	 * @return simple class name of the screen being shown, or an empty string when
	 *         there is none (or Minecraft is not created yet)
	 */
	static String currentScreenName()
	{
		final Screen screen = currentScreen();
		return screen == null ? "" : screen.getClass().getSimpleName();
	}

	/**
	 * Read on the client thread, as screens change their children while running.
	 */
	static List<ScreenElement> currentScreenUIItems()
	{
		return ClientMouseCheck.callOnClientThread(() ->
		{
			final Screen screen = currentScreen();
			return screen == null ? Collections.emptyList() : screenUIItems(screen.children());
		});
	}

	static CreativeTabsInfo currentCreativeTabs()
	{
		return ClientMouseCheck.callOnClientThread(() -> creativeTabs(currentScreen()));
	}

	static CreativeTabsInfo creativeTabs(Screen screen)
	{
		if (!(screen instanceof CreativeScreen))
		{
			final String screenName = screen == null ? "" : screen.getClass().getSimpleName();
			throw HarnessErrors.refusal(harnessConstants.ERROR_SCREEN_NOT_CREATIVE,
					"The active screen is not a creative screen", "screen", screenName);
		}

		final CreativeScreen creativeScreen = (CreativeScreen) screen;
		final ItemGroup[] groups = ItemGroup.GROUPS;
		final int selectedIndex;
		final int currentPage;
		try
		{
			selectedIndex = ObfuscationReflectionHelper.getPrivateValue(CreativeScreen.class, creativeScreen,
					"field_147058_w");
			final Field pageField = CreativeScreen.class.getDeclaredField("tabPage");
			pageField.setAccessible(true); // NOPMD - Forge exposes no accessor for the active tab page
			currentPage = pageField.getInt(null);
		} catch (ReflectiveOperationException | RuntimeException e)
		{
			LOGGER.warn("Unable to read Forge's creative tab selection or page", e);
			throw HarnessErrors.refusal(harnessConstants.ERROR_SCREEN_CREATIVE_TABS_UNAVAILABLE,
					"Unable to read the active tab selection or page", "screen",
					creativeScreen.getClass().getSimpleName());
		}

		if (groups == null || selectedIndex < 0 || selectedIndex >= groups.length || groups[selectedIndex] == null)
		{
			throw HarnessErrors.refusal(harnessConstants.ERROR_SCREEN_CREATIVE_TABS_UNAVAILABLE,
					"The selected tab index does not identify a registered group", "selectedIndex",
					String.valueOf(selectedIndex));
		}

		final int pageCount = Math.max(1, (int) Math.ceil(Math.max(0, groups.length - 12) / 10.0D) + 1);
		if (currentPage < 0 || currentPage >= pageCount)
		{
			throw HarnessErrors.refusal(harnessConstants.ERROR_SCREEN_CREATIVE_TABS_UNAVAILABLE,
					"The active page is outside Forge's tab page range", "currentPage", String.valueOf(currentPage),
					"pageCount", String.valueOf(pageCount));
		}

		final List<CreativeTabInfo> tabs = new ArrayList<>();
		final Set<String> ids = new HashSet<>();
		for (ItemGroup group : groups)
		{
			if (group == null)
			{
				continue;
			}
			final String id = group.getTranslationKey();
			if (id == null || id.isEmpty() || !ids.add(id))
			{
				throw HarnessErrors.refusal(harnessConstants.ERROR_SCREEN_CREATIVE_TABS_UNAVAILABLE,
						"Creative tab translation keys must be non-empty and unique", "id", String.valueOf(id));
			}
			final CreativeTabInfo tab = new CreativeTabInfo().setId(id).setName(I18n.format(id))
					.setPage(group.getTabPage());
			if (group.getTabPage() == currentPage || group == ItemGroup.SEARCH || group == ItemGroup.INVENTORY)
			{
				tab.setBounds(tabBounds(creativeScreen, group));
			}
			tabs.add(tab);
		}

		return new CreativeTabsInfo().setScreen(creativeScreen.getClass().getSimpleName()).setTabs(tabs)
				.setSelectedTabId(groups[selectedIndex].getTranslationKey()).setCurrentPage(currentPage)
				.setPageCount(pageCount);
	}

	private static ScreenBounds tabBounds(CreativeScreen screen, ItemGroup group)
	{
		int offsetX = group.getColumn() * 29;
		if (group == ItemGroup.HOTBAR)
		{
			offsetX = 141;
		} else if (group == ItemGroup.SEARCH || group == ItemGroup.INVENTORY)
		{
			offsetX = 169;
		}
		final int startX = screen.getGuiLeft() + offsetX;
		final int startY = screen.getGuiTop() + (group.isOnTopRow() ? -32 : 136);
		return new ScreenBounds().setStartX(startX).setStartY(startY).setEndX(startX + 28).setEndY(startY + 32);
	}

	static List<ScreenElement> screenUIItems(List<? extends IGuiEventListener> children)
	{
		final List<ScreenElement> items = new ArrayList<>();
		for (IGuiEventListener child : children)
		{
			items.add(screenElement(child));
		}
		return items;
	}

	private static ScreenElement screenElement(IGuiEventListener child)
	{
		final ScreenElement item = new ScreenElement().setClassName(child.getClass().getName())
				.setType(child instanceof Widget ? ScreenElementType.WIDGET : ScreenElementType.COMPONENT)
				.setProperties(Collections.emptyMap()).setContent(CONTENT_FACTORY.create(child));
		if (child instanceof Widget)
		{
			final Widget widget = (Widget) child;
			final boolean enabled = widget.active;
			final boolean visible = widget.visible;
			item.setEnabled(enabled).setVisible(visible).setClickable(enabled && visible)
					.setBounds(new ScreenBounds().setStartX(widget.x).setStartY(widget.y)
							.setEndX(widget.x + widget.getWidth()).setEndY(widget.y + widget.getHeight()));
		}
		return item;
	}

	/**
	 * Forge uses the same screen to show mod loading errors and mod loading
	 * warnings; only the errors mean that loading failed. Forge keeps the errors in
	 * a private field, so it is read reflectively. If that fails, a shown screen is
	 * reported as a failure, since hiding a real failure would be worse.
	 *
	 * @return true if Forge replaced the game with a screen listing mod loading
	 *         errors
	 */
	static boolean hasLoadingErrors()
	{
		final Screen screen = currentScreen();
		if (!(screen instanceof LoadingErrorScreen))
		{
			return false;
		}
		try
		{
			final Field errors = LoadingErrorScreen.class.getDeclaredField("modLoadErrors");
			errors.setAccessible(true); // NOPMD - Forge exposes no accessor for the loading errors
			return !((List<?>) errors.get(screen)).isEmpty();
		} catch (ReflectiveOperationException | RuntimeException e)
		{
			LOGGER.warn("Unable to read Forge's loading errors; reporting the loading error screen as a failure", e);
			return true;
		}
	}

	private static Screen currentScreen()
	{
		return Minecraft.getInstance().currentScreen;
	}
}
