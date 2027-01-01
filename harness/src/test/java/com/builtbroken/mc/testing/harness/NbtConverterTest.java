package com.builtbroken.mc.testing.harness;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.builtbroken.mc.testing.harness.thrift.NbtTag;
import com.builtbroken.mc.testing.harness.thrift.TileEntityInfo;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.nbt.ByteArrayNBT;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.nbt.ListNBT;
import net.minecraft.nbt.LongArrayNBT;
import net.minecraft.nbt.StringNBT;
import org.apache.thrift.TDeserializer;
import org.apache.thrift.TException;
import org.apache.thrift.TSerializer;
import org.apache.thrift.protocol.TBinaryProtocol;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("NBT converter")
class NbtConverterTest
{
	@Test
	@DisplayName("each value keeps its tag type")
	void keepsTagTypes()
	{
		// Arrange
		final CompoundNBT compound = new CompoundNBT();
		compound.putByte("byte", (byte) 1);
		compound.putShort("short", (short) 2);
		compound.putInt("int", 3);
		compound.putLong("long", 4L);
		compound.putFloat("float", 1.5F);
		compound.putDouble("double", 2.5D);
		compound.putString("string", "text");
		compound.put("bytes", new ByteArrayNBT(new byte[]
		{5, 6}));
		compound.putIntArray("ints", new int[]
		{7, 8});
		compound.put("longs", new LongArrayNBT(new long[]
		{9L, 10L}));

		// Act
		final Map<String, NbtTag> tags = NbtConverter.convert(compound);

		// Assert
		final Map<String, NbtTag> expected = new HashMap<>();
		expected.put("byte", NbtTag.byteValue((byte) 1));
		expected.put("short", NbtTag.shortValue((short) 2));
		expected.put("int", NbtTag.intValue(3));
		expected.put("long", NbtTag.longValue(4L));
		expected.put("float", NbtTag.floatValue(1.5D));
		expected.put("double", NbtTag.doubleValue(2.5D));
		expected.put("string", NbtTag.stringValue("text"));
		expected.put("bytes", NbtTag.byteArrayValue(ByteBuffer.wrap(new byte[]
		{5, 6})));
		expected.put("ints", NbtTag.intArrayValue(Arrays.asList(7, 8)));
		expected.put("longs", NbtTag.longArrayValue(Arrays.asList(9L, 10L)));
		assertEquals(expected, tags, "Every tag type must be kept");
	}

	@Test
	@DisplayName("lists and compounds are nested as in the game")
	void nestsListsAndCompounds()
	{
		// Arrange
		final CompoundNBT child = new CompoundNBT();
		child.putString("name", "child");
		final ListNBT children = new ListNBT();
		children.add(child);
		final ListNBT names = new ListNBT();
		names.add(new StringNBT("first"));
		final CompoundNBT compound = new CompoundNBT();
		compound.put("children", children);
		compound.put("names", names);
		compound.put("emptyList", new ListNBT());
		compound.put("emptyCompound", new CompoundNBT());

		// Act
		final Map<String, NbtTag> tags = NbtConverter.convert(compound);

		// Assert
		final Map<String, NbtTag> expected = new HashMap<>();
		expected.put("children", NbtTag.listValue(Collections
				.singletonList(NbtTag.compoundValue(Collections.singletonMap("name", NbtTag.stringValue("child"))))));
		expected.put("names", NbtTag.listValue(Collections.singletonList(NbtTag.stringValue("first"))));
		expected.put("emptyList", NbtTag.listValue(Collections.emptyList()));
		expected.put("emptyCompound", NbtTag.compoundValue(Collections.emptyMap()));
		assertEquals(expected, tags, "Nested tags must keep their structure");
	}

	@Test
	@DisplayName("a deeply nested tag survives the wire format")
	void survivesSerialization() throws TException
	{
		// Arrange
		CompoundNBT compound = new CompoundNBT();
		compound.putInt("value", 1);
		for (int depth = 0; depth < 100; depth++)
		{
			final CompoundNBT parent = new CompoundNBT();
			parent.put("child", compound);
			compound = parent;
		}
		final TileEntityInfo sent = new TileEntityInfo("SomeTile", false).setNbt(NbtConverter.convert(compound));

		// Act
		final TileEntityInfo received = new TileEntityInfo();
		new TDeserializer(new TBinaryProtocol.Factory()).deserialize(received,
				new TSerializer(new TBinaryProtocol.Factory()).serialize(sent));

		// Assert
		assertEquals(sent, received, "The tags must be read as they were written");
	}
}
