package pl.skidam.automodpack_core.protocol;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.Locale;
import java.util.Optional;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import pl.skidam.automodpack_core.env.Environment;
import pl.skidam.automodpack_core.fs.FileCache;
import pl.skidam.automodpack_core.utils.HashUtils;

/**
 * The AutoModpack jar this process is running, and the lineage rule that lets a fork client take that jar from its
 * server instead of from Modrinth.
 */
public final class HostJar {
	private static final Logger LOGGER = LogManager.getLogger(HostJar.class);

	/** Version suffix that marks this fork. Clients on this lineage sync from the server jar. */
	public static final String LINEAGE_MARKER = "-metis.";

	/** Document downloads refuse bodies past 8 MiB, so a hosted jar has to fit that tripwire. */
	public static final long MAX_BYTES = 8L * 1024 * 1024;

	private static final Object HASH_LOCK = new Object();
	private static CachedHash cachedHash;

	private HostJar() {}

	private record CachedHash(Path path, long size, FileTime mtime, String sha1) {}

	/** One readable AutoModpack jar, hashed for advertisement and for the later download check. */
	public record Snapshot(Path file, String fileName, String sha1, long size) {
		public Snapshot {
			if (file == null) throw new IllegalArgumentException("Host jar path is missing");
			if (fileName == null || fileName.isBlank()) throw new IllegalArgumentException("Host jar name is missing");
			if (!HashUtils.isSha1(sha1)) throw new IllegalArgumentException("Host jar hash is missing");
			if (size < 1) throw new IllegalArgumentException("Host jar size is missing");
		}
	}

	/** Whether {@code version} belongs to this fork, including every later {@code metis} build. */
	public static boolean ourVersion(String version) {
		return version != null && version.contains(LINEAGE_MARKER);
	}

	/** The running jar when it is a regular file this host can serve, otherwise empty. */
	public static Optional<Snapshot> current() {
		Environment environment = Environment.installed();
		if (environment == null || environment.thisModJar() == null) return Optional.empty();
		return snapshot(environment.thisModJar(), environment.modVersion());
	}

	public static Optional<Snapshot> snapshot(Path jar, String version) {
		if (jar == null) return Optional.empty();
		try {
			Path file = jar.toAbsolutePath().normalize();
			if (Files.isSymbolicLink(file) || FileCache.statSnapshot(file).isRedirectingLink()) {
				LOGGER.warn(
						"AutoModpack jar {} is a symbolic link, so this host will not offer it for version sync", file);
				return Optional.empty();
			}
			if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) return Optional.empty();
			long size = Files.size(file);
			if (size < 1 || size > MAX_BYTES) {
				LOGGER.warn(
						"AutoModpack jar {} is {} bytes, so this host will not offer it for version sync", file, size);
				return Optional.empty();
			}
			String sha1 = cachedSha1(file);
			if (sha1 == null) return Optional.empty();
			return Optional.of(new Snapshot(file, fileName(file, version), sha1, size));
		} catch (IOException | RuntimeException e) {
			LOGGER.warn("Cannot read the running AutoModpack jar for version sync", e);
			return Optional.empty();
		}
	}

	/** Whether the advertisement names a host jar this client can download. */
	public static boolean advertised(WireJsons.AdvertiseFields ad) {
		return ad != null && HashUtils.isSha1(ad.jarSha1) && ad.jarSize > 0 && ad.jarSize <= MAX_BYTES
				&& safeFileName(ad.jarFileName) != null;
	}

	/**
	 * A client on this lineage takes the server jar when the advertised version or hash differs from the running jar.
	 * Official AutoModpack versions stay on the Modrinth path.
	 */
	public static boolean needsHostUpdate(WireJsons.AdvertiseFields ad, String localVersion, String localSha1) {
		if (!ourVersion(localVersion) || ad == null || !ourVersion(ad.version) || !advertised(ad)) return false;
		Environment environment = Environment.installed();
		if (environment == null) return false;
		if (ad.mcVersion == null || ad.mcVersion.isBlank() || !ad.mcVersion.equals(environment.mcVersion())) {
			return false;
		}
		if (ad.loader != null && !ad.loader.isBlank()
				&& (environment.loader() == null || !ad.loader.equalsIgnoreCase(environment.loader()))) {
			return false;
		}
		if (!ad.version.equals(localVersion)) return true;
		return localSha1 == null || !ad.jarSha1.equalsIgnoreCase(localSha1);
	}

	/** The advertised file name when it is a plain {@code automodpack-*.jar}; otherwise a versioned fallback. */
	public static String safeFileName(String advertised) {
		if (advertised == null || advertised.isBlank()) return null;
		String name = Path.of(advertised).getFileName().toString();
		if (!name.equals(advertised)) return null;
		String lower = name.toLowerCase(Locale.ROOT);
		if (!lower.startsWith("automodpack") || !lower.endsWith(".jar")) return null;
		if (name.indexOf('/') >= 0 || name.indexOf('\\') >= 0) return null;
		return name;
	}

	public static String localHash() {
		Environment environment = Environment.installed();
		if (environment == null || environment.thisModJar() == null) return null;
		try {
			Path file = environment.thisModJar().toAbsolutePath().normalize();
			if (Files.isSymbolicLink(file) || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) return null;
			return cachedSha1(file);
		} catch (IOException | RuntimeException e) {
			LOGGER.warn("Cannot hash the running AutoModpack jar", e);
			return null;
		}
	}

	private static String cachedSha1(Path file) throws IOException {
		FileCache.StatSnapshot snapshot = FileCache.statSnapshot(file);
		synchronized (HASH_LOCK) {
			if (cachedHash != null && cachedHash.path.equals(file) && cachedHash.size == snapshot.size()
					&& cachedHash.mtime.equals(snapshot.lastModifiedTime())) {
				return cachedHash.sha1;
			}
		}
		String sha1 = HashUtils.getHash(file);
		if (sha1 == null) return null;
		synchronized (HASH_LOCK) {
			cachedHash = new CachedHash(file, snapshot.size(), snapshot.lastModifiedTime(), sha1);
		}
		return sha1;
	}

	private static String fileName(Path file, String version) {
		String existing = safeFileName(file.getFileName().toString());
		if (existing != null) return existing;
		if (version == null || version.isBlank()) return "automodpack-mod.jar";
		return "automodpack-" + version + ".jar";
	}
}
