package pl.skidam.automodpack_core.platforms;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import pl.skidam.automodpack_core.protocol.HostJar;
import pl.skidam.automodpack_core.protocol.HttpClientPool;
import pl.skidam.automodpack_core.utils.SemanticVersion;

/**
 * Looks up this lineage's AutoModpack jars on GitHub Releases. Empty {@code github_owner} / {@code github_repo} keep the
 * lookup inert until the repository exists.
 */
public final class GitHubReleases {
	private static final Logger LOGGER = LogManager.getLogger(GitHubReleases.class);
	private static final String PROPERTIES = "/automodpack-github.properties";

	private static String ownerOverride;
	private static String repoOverride;

	private GitHubReleases() {}

	/** One GitHub jar this lineage may install. {@code sha1} is filled after a local hash, not from the API. */
	public record Asset(String version, String fileName, String downloadUrl, long fileSize, String sha1) {
		public Asset withSha1(String hash) {
			return new Asset(version, fileName, downloadUrl, fileSize, hash);
		}
	}

	public static boolean configured() {
		return !owner().isBlank() && !repo().isBlank();
	}

	public static String owner() {
		return resolved(ownerOverride, property("github_owner"));
	}

	public static String repo() {
		return resolved(repoOverride, property("github_repo"));
	}

	/** Tests pin a repository without rewriting the baked-in properties. */
	static void overrideRepository(String owner, String repo) {
		ownerOverride = owner;
		repoOverride = repo;
	}

	public static Asset latestMetis() {
		if (!configured()) return null;
		String url = "https://api.github.com/repos/" + owner() + "/" + repo() + "/releases";
		JsonArray releases = releases(url);
		return releases == null ? null : selectLatest(releases);
	}

	/** Newest non-draft {@code -metis.} release whose asset is {@code automodpack-*.jar}. Official and {@code rc} tags stay out. */
	public static Asset selectLatest(JsonArray releases) {
		if (releases == null) return null;
		Asset best = null;
		SemanticVersion bestVersion = null;
		for (JsonElement element : releases) {
			if (element == null || !element.isJsonObject()) continue;
			JsonObject release = element.getAsJsonObject();
			if (bool(release, "draft")) continue;
			String version = versionOf(release);
			if (!HostJar.ourVersion(version)) continue;
			Asset asset = assetOf(release, version);
			if (asset == null) continue;
			SemanticVersion parsed;
			try {
				parsed = SemanticVersion.parse(version);
			} catch (IllegalArgumentException e) {
				continue;
			}
			if (bestVersion == null || parsed.compareTo(bestVersion) > 0) {
				best = asset;
				bestVersion = parsed;
			}
		}
		return best;
	}

	private static JsonArray releases(String url) {
		try {
			HttpClientPool.Response response = HttpClientPool
					.request(url, Map.of("Accept", "application/vnd.github+json"), null, true);
			if (response.statusCode() != 200) {
				LOGGER.warn("{} responded {} code", url, response.statusCode());
				return null;
			}
			try (InputStreamReader reader = new InputStreamReader(
					new ByteArrayInputStream(response.body()), StandardCharsets.UTF_8)) {
				@SuppressWarnings("deprecation")
				JsonElement element = new JsonParser().parse(reader);
				return element != null && element.isJsonArray() ? element.getAsJsonArray() : null;
			}
		} catch (IOException e) {
			LOGGER.warn("Failed to fetch {}", url, e);
			return null;
		}
	}

	private static Asset assetOf(JsonObject release, String version) {
		if (!release.has("assets") || !release.get("assets").isJsonArray()) return null;
		for (JsonElement element : release.getAsJsonArray("assets")) {
			if (element == null || !element.isJsonObject()) continue;
			JsonObject asset = element.getAsJsonObject();
			String name = string(asset, "name");
			if (name == null) continue;
			String lower = name.toLowerCase(Locale.ROOT);
			if (!lower.startsWith("automodpack") || !lower.endsWith(".jar")) continue;
			if (name.indexOf('/') >= 0 || name.indexOf('\\') >= 0) continue;
			String url = string(asset, "browser_download_url");
			long size = asset.has("size") && asset.get("size").isJsonPrimitive() ? asset.get("size").getAsLong() : 0L;
			if (url == null || url.isBlank() || size < 1) continue;
			return new Asset(version, name, url, size, null);
		}
		return null;
	}

	private static String versionOf(JsonObject release) {
		String tag = string(release, "tag_name");
		if (tag != null && tag.startsWith("v") && tag.length() > 1) tag = tag.substring(1);
		if (HostJar.ourVersion(tag)) return tag;
		String name = string(release, "name");
		if (name != null && name.startsWith("v") && name.length() > 1) name = name.substring(1);
		return name;
	}

	private static boolean bool(JsonObject object, String key) {
		return object.has(key) && object.get(key).isJsonPrimitive() && object.get(key).getAsBoolean();
	}

	private static String string(JsonObject object, String key) {
		if (!object.has(key) || object.get(key).isJsonNull()) return null;
		return object.get(key).getAsString();
	}

	private static String property(String key) {
		try (InputStream in = GitHubReleases.class.getResourceAsStream(PROPERTIES)) {
			if (in == null) return "";
			Properties properties = new Properties();
			properties.load(in);
			String value = properties.getProperty(key, "");
			return value == null ? "" : value.trim();
		} catch (IOException e) {
			LOGGER.warn("Cannot read {}", PROPERTIES, e);
			return "";
		}
	}

	/**
	 * A non-null override replaces the baked-in value, including a blank string so tests can force the lookup off after
	 * {@code github_owner} and {@code github_repo} are set.
	 */
	private static String resolved(String override, String baked) {
		if (override != null) return override.trim();
		return baked == null ? "" : baked;
	}
}
