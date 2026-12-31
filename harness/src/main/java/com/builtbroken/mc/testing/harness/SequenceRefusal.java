package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.HarnessError;
import com.builtbroken.mc.testing.harness.thrift.OperationPayload;
import lombok.Getter;

/** Why a sequence ended early, with what each of its steps did. */
@Getter
final class SequenceRefusal extends HarnessRefusal
{
	private static final long serialVersionUID = 1L;

	private final OperationPayload payload;

	SequenceRefusal(HarnessError error, OperationPayload payload)
	{
		super(error);
		this.payload = payload;
	}
}
