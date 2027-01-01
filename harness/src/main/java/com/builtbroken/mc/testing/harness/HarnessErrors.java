package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.HarnessError;
import com.builtbroken.mc.testing.harness.thrift.harnessConstants;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * The one place that builds a {@link HarnessError}, so every key always comes
 * with the same message.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class HarnessErrors
{
	private static final Logger LOGGER = LogManager.getLogger(HarnessErrors.class);
	private static final Map<String, String> MESSAGES = buildMessages();

	/**
	 * @param cause
	 *            why something failed
	 * @param source
	 *            what failed, for the log when the cause is unexpected
	 * @return the refusal's own error, or error.internal for anything else
	 */
	static HarnessError errorOf(Throwable cause, String source)
	{
		if (cause instanceof HarnessRefusal)
		{
			return ((HarnessRefusal) cause).getError();
		}
		LOGGER.error("Unexpected error in harness {}", source, cause);
		return error(harnessConstants.ERROR_INTERNAL);
	}

	static HarnessError error(String key)
	{
		return error(key, null, Collections.emptyMap());
	}

	/**
	 * @param key
	 *            one of the {@code ERROR_} constants
	 * @param reason
	 *            what is specific to this failure, appended to the message, or null
	 * @param details
	 *            values a script may need
	 */
	static HarnessError error(String key, String reason, Map<String, String> details)
	{
		final String message = MESSAGES.get(key);
		if (message == null)
		{
			throw new IllegalArgumentException("No message is defined for the error key " + key);
		}
		return new HarnessError(key, reason == null ? message : message + ": " + reason, details);
	}

	static HarnessRefusal refusal(String key)
	{
		return new HarnessRefusal(error(key));
	}

	/**
	 * @param details
	 *            names and values in turns
	 */
	static HarnessRefusal refusal(String key, String reason, String... details)
	{
		final Map<String, String> values = new LinkedHashMap<>();
		for (int index = 0; index + 1 < details.length; index += 2)
		{
			values.put(details[index], String.valueOf(details[index + 1]));
		}
		return new HarnessRefusal(error(key, reason, values));
	}

	private static Map<String, String> buildMessages()
	{
		final Map<String, String> messages = new LinkedHashMap<>();
		messages.put(harnessConstants.ERROR_GAME_NOT_READY, "Call failed because the game has not finished loading");
		messages.put(harnessConstants.ERROR_GAME_LOADING_FAILED, "Call failed because mod loading failed");
		messages.put(harnessConstants.ERROR_GAME_STOPPING, "Call failed due to game server shutting down");
		messages.put(harnessConstants.ERROR_SERVER_NOT_RUNNING, "Call failed because no server is running");
		messages.put(harnessConstants.ERROR_SERVER_STOPPING, "Call failed because the server is stopping");
		messages.put(harnessConstants.ERROR_WORLD_NOT_LOADED, "Call failed because no world is loaded");
		messages.put(harnessConstants.ERROR_DIMENSION_UNKNOWN, "Call failed because the dimension is not registered");
		messages.put(harnessConstants.ERROR_DIMENSION_NOT_LOADED, "Call failed because the dimension is not loaded");
		messages.put(harnessConstants.ERROR_PLAYER_NOT_FOUND, "Call failed because no online player matches");
		messages.put(harnessConstants.ERROR_ENTITY_NOT_FOUND,
				"Call failed because no loaded entity or online player matches");
		messages.put(harnessConstants.ERROR_TILE_ENTITY_SAVE_FAILED,
				"Call failed because the tile entity threw while saving its NBT; see the game log");
		messages.put(harnessConstants.ERROR_TILE_ENTITY_NOT_FOUND,
				"Call failed because there is no tile entity at the position");
		messages.put(harnessConstants.ERROR_CHUNK_NOT_LOADED, "Call failed because the chunk is not loaded");
		messages.put(harnessConstants.ERROR_ITEM_NOT_FOUND, "Call failed because the slot holds no item stack");
		messages.put(harnessConstants.ERROR_ITEM_UNKNOWN, "Call failed because the item registry name is unknown");
		messages.put(harnessConstants.ERROR_ITEM_SAVE_FAILED,
				"Call failed because the item stack threw while saving its NBT; see the game log");
		messages.put(harnessConstants.ERROR_BLOCK_UNKNOWN, "Call failed because the block registry name is unknown");
		messages.put(harnessConstants.ERROR_ENTITY_TYPE_UNKNOWN,
				"Call failed because the entity type registry name is unknown");
		messages.put(harnessConstants.ERROR_SCREEN_NO_CONTAINER, "Call failed because no container screen is open");
		messages.put(harnessConstants.ERROR_SCREEN_NOT_CREATIVE,
				"Call failed because the active screen is not a creative screen");
		messages.put(harnessConstants.ERROR_SCREEN_CREATIVE_TABS_UNAVAILABLE,
				"Call failed because the creative tab state could not be read");
		messages.put(harnessConstants.ERROR_GAMERULE_UNKNOWN, "Call failed because the game rule is not registered");
		messages.put(harnessConstants.ERROR_GAMERULE_INVALID_VALUE,
				"Call failed because the game rule does not accept the value");
		messages.put(harnessConstants.ERROR_INPUT_NO_TARGET, "Call failed because nothing is accepting the input");
		messages.put(harnessConstants.ERROR_INPUT_POSITION_MISMATCH,
				"Nothing was pressed because the cursor is not at the expected position");
		messages.put(harnessConstants.ERROR_INPUT_INVALID_KEY, "Call failed because the key input is not valid");
		messages.put(harnessConstants.ERROR_INPUT_INVALID_BUTTON, "Call failed because the mouse button is not valid");
		messages.put(harnessConstants.ERROR_INPUT_INVALID_SCROLL, "Call failed because the mouse scroll is not valid");
		messages.put(harnessConstants.ERROR_WINDOW_UNAVAILABLE, "Call failed because the game window is not available");
		messages.put(harnessConstants.ERROR_REQUEST_INVALID, "Call failed because the request is not valid");
		messages.put(harnessConstants.ERROR_ENDPOINT_UNSUPPORTED_ENVIRONMENT,
				"Call failed because the endpoint does not work in this environment");
		messages.put(harnessConstants.ERROR_OPERATION_TIMEOUT, "Call failed because the game did not respond in time");
		messages.put(harnessConstants.ERROR_OPERATION_CANCELLED, "The operation was cancelled");
		messages.put(harnessConstants.ERROR_OPERATION_UNKNOWN, "The operation is not known or has expired");
		messages.put(harnessConstants.ERROR_OPERATION_CAPACITY,
				"Call failed because too many operations are in progress");
		messages.put(harnessConstants.ERROR_INTERNAL,
				"Call failed because of an unexpected harness error; see the game log");
		return Collections.unmodifiableMap(messages);
	}
}
