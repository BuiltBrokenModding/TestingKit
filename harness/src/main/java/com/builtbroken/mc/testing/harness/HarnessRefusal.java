package com.builtbroken.mc.testing.harness;

import com.builtbroken.mc.testing.harness.thrift.HarnessError;
import lombok.Getter;

/**
 * Why a call cannot be carried out. It is unchecked so that it can leave a
 * game-thread task; the service handler turns it into the Thrift failure.
 */
@Getter
public class HarnessRefusal extends RuntimeException
{
	private static final long serialVersionUID = 1L;

	private final HarnessError error;

	public HarnessRefusal(HarnessError error)
	{
		super(error.getKey() + ": " + error.getMessage());
		this.error = error;
	}
}
