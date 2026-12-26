package pl.skidam.automodpack_core.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import pl.skidam.automodpack_core.TestEnvironment;
import pl.skidam.automodpack_core.env.Environment;
import pl.skidam.automodpack_core.utils.HashUtils;

class HostJarTest {
	@TempDir
	Path temporaryDirectory;

	private Environment previousEnvironment;

	@BeforeEach
	void installEnvironment() {
		previousEnvironment = TestEnvironment.swap("neoforge", "1.21.1", "5.0.0-metis.1", "21.1.268");
	}

	@AfterEach
	void restoreEnvironment() {
		TestEnvironment.restore(previousEnvironment);
	}

	@Test
	void lineageStartsAtThisForkAndIgnoresOfficialVersions() {
		assertTrue(HostJar.ourVersion("5.0.0-metis.1"));
		assertTrue(HostJar.ourVersion("5.0.0-metis.2"));
		assertFalse(HostJar.ourVersion("5.0.0-rc.11"));
		assertFalse(HostJar.ourVersion("5.0.0"));
		assertFalse(HostJar.ourVersion(null));
	}

	@Test
	void snapshotHashesAReadableJarAndRejectsAMissingOne() throws Exception {
		Path jar = temporaryDirectory.resolve("automodpack-5.0.0-metis.1.jar");
		Files.writeString(jar, "fork-jar", StandardCharsets.UTF_8);

		HostJar.Snapshot snapshot = HostJar.snapshot(jar, "5.0.0-metis.1").orElseThrow();
		assertEquals(jar.toAbsolutePath().normalize(), snapshot.file());
		assertEquals("automodpack-5.0.0-metis.1.jar", snapshot.fileName());
		assertEquals(HashUtils.getHash(jar), snapshot.sha1());
		assertEquals(Files.size(jar), snapshot.size());
		assertTrue(HostJar.snapshot(temporaryDirectory.resolve("missing.jar"), "5.0.0-metis.1").isEmpty());
	}

	@Test
	void snapshotRefusesASymbolicLink() throws Exception {
		Path target = temporaryDirectory.resolve("real.jar");
		Files.writeString(target, "fork-jar", StandardCharsets.UTF_8);
		Path link = temporaryDirectory.resolve("automodpack-5.0.0-metis.1.jar");
		Files.createSymbolicLink(link, target);
		assertTrue(HostJar.snapshot(link, "5.0.0-metis.1").isEmpty());
	}

	@Test
	void hostUpdateNeedsThisLineageAndADifferentVersionOrHash() throws Exception {
		Path jar = temporaryDirectory.resolve("automodpack-5.0.0-metis.1.jar");
		Files.writeString(jar, "fork-jar", StandardCharsets.UTF_8);
		HostJar.Snapshot snapshot = HostJar.snapshot(jar, "5.0.0-metis.1").orElseThrow();

		WireJsons.AdvertiseFields ad = advertised(snapshot, "5.0.0-metis.1");
		assertFalse(HostJar.needsHostUpdate(ad, "5.0.0-metis.1", snapshot.sha1()));
		assertTrue(HostJar.needsHostUpdate(ad, "5.0.0-metis.1", "0".repeat(40)));
		assertTrue(HostJar.needsHostUpdate(advertised(snapshot, "5.0.0-metis.2"), "5.0.0-metis.1", snapshot.sha1()));
		assertFalse(HostJar.needsHostUpdate(ad, "5.0.0-rc.11", snapshot.sha1()));
		ad.version = "5.0.0-rc.11";
		assertFalse(HostJar.needsHostUpdate(ad, "5.0.0-metis.1", snapshot.sha1()));
	}

	@Test
	void hostUpdateRequiresTheAdvertisedMinecraftVersionAndLoader() throws Exception {
		Path jar = temporaryDirectory.resolve("automodpack-5.0.0-metis.1.jar");
		Files.writeString(jar, "fork-jar", StandardCharsets.UTF_8);
		HostJar.Snapshot snapshot = HostJar.snapshot(jar, "5.0.0-metis.1").orElseThrow();

		WireJsons.AdvertiseFields otherGame = advertised(snapshot, "5.0.0-metis.2");
		otherGame.mcVersion = "1.20.1";
		assertFalse(HostJar.needsHostUpdate(otherGame, "5.0.0-metis.1", snapshot.sha1()));

		WireJsons.AdvertiseFields otherLoader = advertised(snapshot, "5.0.0-metis.2");
		otherLoader.loader = "fabric";
		assertFalse(HostJar.needsHostUpdate(otherLoader, "5.0.0-metis.1", snapshot.sha1()));

		WireJsons.AdvertiseFields matchingLoader = advertised(snapshot, "5.0.0-metis.2");
		matchingLoader.loader = "neoforge";
		assertTrue(HostJar.needsHostUpdate(matchingLoader, "5.0.0-metis.1", snapshot.sha1()));
	}

	@Test
	void advertisedFileNamesStayInsideTheModsFolder() {
		assertEquals("automodpack-5.0.0-metis.1.jar", HostJar.safeFileName("automodpack-5.0.0-metis.1.jar"));
		assertNull(HostJar.safeFileName("../mod.jar"));
		assertNull(HostJar.safeFileName("mods/automodpack-mod.jar"));
		assertNull(HostJar.safeFileName("notes.txt"));
	}

	private static WireJsons.AdvertiseFields advertised(HostJar.Snapshot snapshot, String version) {
		WireJsons.AdvertiseFields ad = new WireJsons.AdvertiseFields();
		ad.version = version;
		ad.mcVersion = "1.21.1";
		ad.jarSha1 = snapshot.sha1();
		ad.jarSize = snapshot.size();
		ad.jarFileName = snapshot.fileName();
		return ad;
	}
}
