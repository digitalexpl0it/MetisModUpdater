package pl.skidam.automodpack_core.modpack.boot;

import java.util.List;

/** What the group check found, worded for the admin: one problem per cause, the ones that hit default players first. */
public record BootReport(List<Problem> problems) {
	public static final BootReport CLEAN = new BootReport(List.of());

	public BootReport {
		problems = List.copyOf(problems);
	}

	/**
	 * {@code headline} says who is affected, {@code lines} say why and what to do about it. {@code requiredByDefault} is
	 * a missing or wrong-version required mod for a player who changes nothing; publishing that pack is refused.
	 */
	public record Problem(String headline, List<String> lines, boolean byDefault, boolean requiredByDefault) {
		public Problem {
			lines = List.copyOf(lines);
		}

		public Problem(String headline, List<String> lines, boolean byDefault) {
			this(headline, lines, byDefault, false);
		}
	}

	/** The problems a player who changes nothing runs into. */
	public List<Problem> byDefault() {
		return problems.stream().filter(Problem::byDefault).toList();
	}

	/** Required-mod problems that stop a default player from starting the game. */
	public List<Problem> requiredByDefault() {
		return problems.stream().filter(Problem::requiredByDefault).toList();
	}
}
