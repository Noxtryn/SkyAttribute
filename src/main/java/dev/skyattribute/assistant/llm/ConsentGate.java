package dev.skyattribute.assistant.llm;

import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Tor vor jedem Weg außerhalb dieses Rechners: Ohne Einwilligung des Spielers geht nichts hinaus – keine Anfrage, keine
 * Prüfung. Dann antworten die Regeln, mit dem kurzen Grund "Senden noch nicht erlaubt".
 */
public final class ConsentGate implements LlmClient {
	private final LlmClient inner;
	private final BooleanSupplier allowed;

	public ConsentGate(LlmClient inner, BooleanSupplier allowed) {
		this.inner = inner;
		this.allowed = allowed;
	}

	@Override
	public Health health() {
		if (!allowed.getAsBoolean()) return new Health(State.ERROR, "", "", List.of(), "Not allowed to send yet");
		return inner.health();
	}

	@Override
	public Result chat(Request req, Progress p, Cancel cancel) throws LlmException {
		if (!allowed.getAsBoolean()) throw new LlmException(LlmException.Kind.CONSENT, "consent missing");
		return inner.chat(req, p, cancel);
	}

	@Override
	public void unload() {
		if (allowed.getAsBoolean()) inner.unload();
	}

	@Override
	public Memory memory() {
		return allowed.getAsBoolean() ? inner.memory() : new Memory(-1, -1);
	}

	@Override
	public String via() {
		return inner.via();
	}

	@Override
	public boolean canWriteText() {
		return inner.canWriteText();
	}
}
