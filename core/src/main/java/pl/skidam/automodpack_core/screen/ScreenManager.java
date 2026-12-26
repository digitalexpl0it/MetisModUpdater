package pl.skidam.automodpack_core.screen;

import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import pl.skidam.automodpack_core.modpack.generation.SelectedModpackTarget;
import pl.skidam.automodpack_core.protocol.CertificateTrustCancelledException;
import pl.skidam.automodpack_core.protocol.ManualVerify;
import pl.skidam.automodpack_core.utils.Throwables;
import pl.skidam.automodpack_core.utils.WorkStatus;

public final class ScreenManager {
	private static final Logger LOGGER = LogManager.getLogger(ScreenManager.class);

	private static final long CLIENT_TASK_REQUEUE_MILLIS = 1000;

	private static volatile ScreenService instance = new ScreenService() {
	};

	private ScreenManager() {}

	public static void install(ScreenService screenService) {
		instance = Objects.requireNonNull(screenService, "screenService");
	}

	public static void download(DownloadView download, String modpackName) {
		download(download, modpackName, null);
	}

	public static void download(DownloadView download, String modpackName, Runnable onCancel) {
		instance.download(download, modpackName, onCancel);
	}

	public static void manualDownload(ManualDownloadView session, String modpackName, Runnable onCancel) {
		instance.manualDownload(session, modpackName, onCancel);
	}

	public static void changelog(Changelogs changelogs) {
		instance.changelog(changelogs);
	}

	public static void restart(UpdateType updateType, Changelogs changelogs) {
		instance.restart(updateType, changelogs);
	}

	public static void restart(
			UpdateType updateType,
			Changelogs changelogs,
			LiveLoadStatus liveLoad,
			Runnable onContinue) {
		instance.restart(updateType, changelogs, liveLoad, onContinue);
	}

	public static void completeWithoutRestart() {
		instance.completeWithoutRestart();
	}

	public static void welcome(ReviewPayload payload) {
		instance.welcome(payload);
	}

	public static boolean preview(PreviewPayload payload) {
		return instance.preview(payload);
	}

	public static void history(HistoryViewRequest request) {
		instance.history(Objects.requireNonNull(request, "history request"));
	}

	/** Logs and presents an operational failure exactly once through the installed screen adapter. */
	public static void failure(FailureRequest request) {
		Objects.requireNonNull(request, "request");
		if (CertificateTrustCancelledException.is(request.cause())) return;
		if (Throwables.findCause(request.cause(), InterruptedException.class) != null) return;
		String previousScreen = getScreenKind().orElse("none");
		LOGGER.error(
				"AutoModpack client failure [{}] ({}) on {}", request.category().key(), request.messageKey(),
				previousScreen, request.cause());
		instance.show(Prompts.failure(request)).thenAccept(answer -> {
			if (Prompts.RETRY.equals(answer) && request.retryAction() != null) request.retryAction().run();
		});
	}

	/** Shows a standard prompt and answers with the selected action id, or the safe close answer on Esc. */
	public static CompletableFuture<String> show(Prompt prompt) {
		return instance.show(Objects.requireNonNull(prompt, "prompt"));
	}

	/**
	 * First join of a server nothing vouches for yet. Accept pins the certificate and signer the same way Verify and Skip
	 * used to; Cancel installs nothing.
	 */
	public static void validation(ManualVerify verify, String origin, Runnable validated, Runnable canceled) {
		Objects.requireNonNull(verify, "verify");
		instance.show(Prompts.welcomeJoin(origin)).thenAccept(answer -> {
			if (Prompts.ACCEPT.equals(answer)) {
				waiting();
				validated.run();
				return;
			}
			canceled.run();
		});
	}

	/**
	 * Opens group selection when the pack has choosable groups that still need a player choice. Headless adapters
	 * continue immediately with the current selection.
	 */
	public static boolean chooseGroups(
			SelectedModpackTarget target,
			String origin,
			Set<String> newGroups,
			ReviewConsent actions,
			Runnable onChosen,
			Runnable onCancel) {
		return instance.chooseGroups(
				Objects.requireNonNull(target, "target"), origin == null ? "" : origin,
				newGroups == null ? Set.of() : newGroups, actions, onChosen, onCancel);
	}

	public static void originChange(
			String modpackName,
			String approvedOrigins,
			String newOrigin,
			Runnable allowed,
			Runnable refused) {
		instance.show(Prompts.originChange(modpackName, approvedOrigins, newOrigin)).thenAccept(answer -> {
			if (Prompts.ALLOW.equals(answer)) allowed.run();
			else refused.run();
		});
	}

	public static void detachedJoin(
			String modpackName,
			boolean headMatchesActive,
			Runnable continueJoin,
			Runnable syncNow) {
		instance.show(Prompts.detachedJoin(modpackName, headMatchesActive)).thenAccept(answer -> {
			if (Prompts.SYNC_NOW.equals(answer)) syncNow.run();
			else continueJoin.run();
		});
	}

	public static void modpackOffer(String origin, Runnable syncModpack, Runnable joinWithout, Runnable cancel) {
		instance.show(Prompts.offer(origin)).thenAccept(answer -> {
			switch (answer) {
				case Prompts.JOIN_WITHOUT -> joinWithout.run();
				case Prompts.SYNC_MODPACK -> syncModpack.run();
				default -> cancel.run();
			}
		});
	}

	public static void versionOffer(
			String serverAmVersion,
			String ourAmVersion,
			boolean canUpdate,
			Runnable update,
			Runnable joinWithout,
			Runnable cancel) {
		instance.show(Prompts.versionOffer(serverAmVersion, ourAmVersion, canUpdate)).thenAccept(answer -> {
			switch (answer) {
				case Prompts.JOIN_WITHOUT -> joinWithout.run();
				case Prompts.UPDATE -> update.run();
				default -> cancel.run();
			}
		});
	}

	public static void waiting() {
		waiting(null);
	}

	/** Runs a task on the client thread; headless adapters run it inline. */
	public static void clientThread(Runnable task) {
		instance.clientThread(task);
	}

	/**
	 * Runs a task on the client thread and waits for its result. Minecraft drops every task queued there when the player
	 * leaves a world, so the task is queued again until it has run once.
	 */
	public static <T> T callOnClientThread(Callable<T> task) throws InterruptedException, ExecutionException {
		FutureTask<T> once = new FutureTask<>(task);
		while (true) {
			instance.clientThread(once);
			try {
				return once.get(CLIENT_TASK_REQUEUE_MILLIS, TimeUnit.MILLISECONDS);
			} catch (TimeoutException queuedOrDropped) {
				// Queueing a task that is still waiting, running or done changes nothing: it runs only once.
			}
		}
	}

	/** Runs a task off the player thread and answers with its handle; the headless adapter runs it inline. */
	public static Future<?> background(Runnable task) {
		return instance.background(task);
	}

	public static void waiting(Runnable onCancel) {
		WorkStatus.reset();
		instance.waiting(onCancel);
	}

	public static void restore() {
		instance.restore();
	}

	public static void discardReturnTarget() {
		instance.discardReturnTarget();
	}

	public static boolean hasScreen() {
		return instance.getScreenKind().isPresent();
	}

	public static Optional<String> getScreenKind() {
		return instance.getScreenKind();
	}
}
