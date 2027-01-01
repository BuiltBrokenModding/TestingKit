package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.NbtTag;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import net.minecraft.nbt.ByteArrayNBT;
import net.minecraft.nbt.CompoundNBT;
import net.minecraft.nbt.INBT;
import net.minecraft.nbt.IntArrayNBT;
import net.minecraft.nbt.ListNBT;
import net.minecraft.nbt.LongArrayNBT;
import net.minecraft.nbt.NumberNBT;
import net.minecraftforge.common.util.Constants;

/** Copies NBT into the harness wire types. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class NbtConverter
{
	/**
	 * @return the child tags of the compound by name
	 */
	static Map<String, NbtTag> convert(CompoundNBT compound)
	{
		final Map<String, NbtTag> tags = new HashMap<>();
		for (final String name : compound.keySet())
		{
			tags.put(name, convertTag(compound.get(name)));
		}
		return tags;
	}

	@SuppressWarnings("PMD.CyclomaticComplexity") // One case for each tag type
	private static NbtTag convertTag(INBT tag)
	{
		switch (tag.getId())
		{
			case Constants.NBT.TAG_BYTE :
				return NbtTag.byteValue(((NumberNBT) tag).getByte());
			case Constants.NBT.TAG_SHORT :
				return NbtTag.shortValue(((NumberNBT) tag).getShort());
			case Constants.NBT.TAG_INT :
				return NbtTag.intValue(((NumberNBT) tag).getInt());
			case Constants.NBT.TAG_LONG :
				return NbtTag.longValue(((NumberNBT) tag).getLong());
			case Constants.NBT.TAG_FLOAT :
				return NbtTag.floatValue(((NumberNBT) tag).getFloat());
			case Constants.NBT.TAG_DOUBLE :
				return NbtTag.doubleValue(((NumberNBT) tag).getDouble());
			case Constants.NBT.TAG_BYTE_ARRAY :
				return NbtTag.byteArrayValue(ByteBuffer.wrap(((ByteArrayNBT) tag).getByteArray()));
			case Constants.NBT.TAG_STRING :
				return NbtTag.stringValue(tag.getString());
			case Constants.NBT.TAG_LIST :
				return NbtTag
						.listValue(((ListNBT) tag).stream().map(NbtConverter::convertTag).collect(Collectors.toList()));
			case Constants.NBT.TAG_COMPOUND :
				return NbtTag.compoundValue(convert((CompoundNBT) tag));
			case Constants.NBT.TAG_INT_ARRAY :
				return NbtTag.intArrayValue(
						Arrays.stream(((IntArrayNBT) tag).getIntArray()).boxed().collect(Collectors.toList()));
			case Constants.NBT.TAG_LONG_ARRAY :
				return NbtTag.longArrayValue(
						Arrays.stream(((LongArrayNBT) tag).getAsLongArray()).boxed().collect(Collectors.toList()));
			default :
				throw new IllegalArgumentException("Unknown NBT tag type " + tag.getId());
		}
	}
}
