package pl.skidam.automodpack_core.protocol.netty;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.netty.channel.embedded.EmbeddedChannel;

import pl.skidam.automodpack_core.TestEnvironment;
import pl.skidam.automodpack_core.env.Environment;
import pl.skidam.automodpack_core.env.EnvironmentType;
import pl.skidam.automodpack_core.env.ModPlatform;
import pl.skidam.automodpack_core.protocol.ContractRoutes;
import pl.skidam.automodpack_core.utils.HashUtils;

/** {@code /automodpack-mod.jar}: unauthenticated wherever the advertisement is served. */
class HostJarServingTest extends HttpContractFixtures {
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
	void servedWithoutASecretOnPackAndAdvertiseOnlyListeners() throws Exception {
		Path jar = tempDir.resolve("automodpack-5.0.0-metis.1.jar");
		Files.writeString(jar, "hosted-automodpack-jar", StandardCharsets.UTF_8);
		TestEnvironment.swap(
				EnvironmentType.SERVER, ModPlatform.NEOFORGE, "neoforge", "1.21.1", "21.1.268", "5.0.0-metis.1", jar);
		server = new NettyServer(tempDir);
		server.clearAdvertisement();

		byte[] expected = Files.readAllBytes(jar);
		EmbeddedChannel pack = channel();
		EmbeddedChannel advertiseOnly = advertiseOnlyChannel();
		assertArrayEquals(expected, bodyOf(exchangeBytes(pack, request("/" + ContractRoutes.AUTOMODPACK_JAR_KEY))));
		assertArrayEquals(
				expected, bodyOf(exchangeBytes(advertiseOnly, request("/" + ContractRoutes.AUTOMODPACK_JAR_KEY))));
		assertEquals(HashUtils.getHash(jar), server.advertisement().jarSha1);
		assertEquals(Files.size(jar), server.advertisement().jarSize);
		assertEquals("automodpack-5.0.0-metis.1.jar", server.advertisement().jarFileName);
		assertTrue(server.advertisement().jarSha1 != null);
	}

	@Test
	void hostedJarRefreshesWhenTheRunningFileChanges() throws Exception {
		Path jar = tempDir.resolve("automodpack-5.0.0-metis.1.jar");
		Files.writeString(jar, "hosted-automodpack-jar", StandardCharsets.UTF_8);
		TestEnvironment.swap(
				EnvironmentType.SERVER, ModPlatform.NEOFORGE, "neoforge", "1.21.1", "21.1.268", "5.0.0-metis.1", jar);
		server = new NettyServer(tempDir);
		server.clearAdvertisement();
		assertEquals(HashUtils.getHash(jar), server.advertisement().jarSha1);

		Files.writeString(jar, "hosted-automodpack-jar-replaced", StandardCharsets.UTF_8);
		assertEquals(HashUtils.getHash(jar), server.advertisement().jarSha1);
		assertArrayEquals(
				Files.readAllBytes(jar),
				bodyOf(exchangeBytes(channel(), request("/" + ContractRoutes.AUTOMODPACK_JAR_KEY))));
	}

	@Test
	void missingWhenTheHostHasNoReadableJar() {
		TestEnvironment.restore(null);
		server = new NettyServer(tempDir);
		server.clearAdvertisement();
		assertEquals(
				"HTTP/1.1 404 Not Found",
				statusOf(exchange(channel(), request("/" + ContractRoutes.AUTOMODPACK_JAR_KEY))));
	}
}
