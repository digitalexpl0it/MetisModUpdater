package pl.skidam.automodpack_core.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import pl.skidam.automodpack_core.TestEnvironment;
import pl.skidam.automodpack_core.env.Environment;
import pl.skidam.automodpack_core.env.EnvironmentType;
import pl.skidam.automodpack_core.env.ModPlatform;
import pl.skidam.automodpack_core.fs.FileIntegrity;
import pl.skidam.automodpack_core.storage.TestDataRoot;
import pl.skidam.automodpack_core.update.ClientStorage;
import pl.skidam.automodpack_core.utils.HashUtils;

class SelfUpdaterHostJarTest {
	@TempDir
	Path temporaryDirectory;

	private Environment previousEnvironment;

	@BeforeEach
	void captureEnvironment() {
		previousEnvironment = Environment.installed();
	}

	@AfterEach
	void restoreEnvironment() {
		TestEnvironment.restore(previousEnvironment);
	}

	@Test
	void stagedHostJarPublishesThroughCasAndLeavesOneModsJar() throws Exception {
		ClientStorage storage = TestDataRoot
				.openWithMods(temporaryDirectory.resolve("game"), temporaryDirectory.resolve("data"));
		Path current = writeAutomodpack(storage.modsDirectory().resolve("automodpack-old.jar"), "5.0.0-metis.1");
		Path staged = writeAutomodpack(temporaryDirectory.resolve("staged.jar"), "5.0.0-metis.2");
		String sha1 = HashUtils.getHash(staged);
		long size = Files.size(staged);
		TestEnvironment.swap(
				EnvironmentType.CLIENT, ModPlatform.NEOFORGE, "neoforge", "1.21.1", "21.1.268", "5.0.0-metis.1",
				current);

		SelfUpdater.InstallOutcome outcome = SelfUpdater.commitStagedJar(
				storage.gameDirectory(), storage.dataLocation(), current,
				storage.modsDirectory().resolve("automodpack-5.0.0-metis.2.jar"), staged, sha1, size,
				HashUtils.getHash(current), "hash mismatch");

		assertInstanceOf(SelfUpdater.InstallOutcome.Restarting.class, outcome);
		assertTrue(FileIntegrity.matches(storage.objectFile(sha1), size, sha1));
		assertTrue(Files.notExists(staged));
		try (Stream<Path> jars = Files.list(storage.modsDirectory())) {
			assertEquals(1, jars.filter(path -> path.getFileName().toString().startsWith("automodpack")).count());
		}
		assertTrue(FileIntegrity.matches(storage.modsDirectory().resolve("automodpack-5.0.0-metis.2.jar"), size, sha1));
	}

	@Test
	void hashMismatchFailsBeforeTheSwap() throws Exception {
		ClientStorage storage = TestDataRoot
				.openWithMods(temporaryDirectory.resolve("game"), temporaryDirectory.resolve("data"));
		Path current = writeAutomodpack(storage.modsDirectory().resolve("automodpack-old.jar"), "5.0.0-metis.1");
		Path staged = writeAutomodpack(temporaryDirectory.resolve("staged.jar"), "5.0.0-metis.2");
		TestEnvironment.swap(
				EnvironmentType.CLIENT, ModPlatform.NEOFORGE, "neoforge", "1.21.1", "21.1.268", "5.0.0-metis.1",
				current);

		SelfUpdater.InstallOutcome outcome;
		try {
			outcome = SelfUpdater.commitStagedJar(
					storage.gameDirectory(), storage.dataLocation(), current,
					storage.modsDirectory().resolve("automodpack-5.0.0-metis.2.jar"), staged, "0".repeat(40),
					Files.size(staged), HashUtils.getHash(current),
					"Downloaded server AutoModpack JAR failed verification");
		} catch (IllegalStateException e) {
			assertTrue(e.getMessage().contains("failed verification"));
			assertTrue(Files.exists(current));
			return;
		}
		assertInstanceOf(SelfUpdater.InstallOutcome.Failed.class, outcome);
		assertTrue(Files.exists(current));
	}

	@Test
	void nonMetisJarIsRejected() throws Exception {
		ClientStorage storage = TestDataRoot
				.openWithMods(temporaryDirectory.resolve("game"), temporaryDirectory.resolve("data"));
		Path current = writeAutomodpack(storage.modsDirectory().resolve("automodpack-old.jar"), "5.0.0-metis.1");
		Path staged = writeAutomodpack(temporaryDirectory.resolve("official.jar"), "5.0.0-rc.11");
		String sha1 = HashUtils.getHash(staged);
		TestEnvironment.swap(
				EnvironmentType.CLIENT, ModPlatform.NEOFORGE, "neoforge", "1.21.1", "21.1.268", "5.0.0-metis.1",
				current);

		try {
			SelfUpdater.commitStagedJar(
					storage.gameDirectory(), storage.dataLocation(), current,
					storage.modsDirectory().resolve("automodpack-official.jar"), staged, sha1, Files.size(staged),
					HashUtils.getHash(current), "hash mismatch");
		} catch (IllegalStateException e) {
			assertTrue(e.getMessage().contains("lineage"), e.getMessage());
			assertTrue(Files.exists(current));
			return;
		}
		throw new AssertionError("official jar should have been refused");
	}

	private static Path writeAutomodpack(Path path, String version) throws IOException {
		Files.createDirectories(path.getParent());
		String toml = "modLoader = \"javafml\"\nloaderVersion = \"[1,)\"\n[[mods]]\nmodId = \"automodpack\"\nversion = \""
				+ version + "\"\n";
		try (JarOutputStream jar = new JarOutputStream(Files.newOutputStream(path))) {
			jar.putNextEntry(new JarEntry("META-INF/neoforge.mods.toml"));
			jar.write(toml.getBytes(StandardCharsets.UTF_8));
			jar.closeEntry();
		}
		return path;
	}
}
