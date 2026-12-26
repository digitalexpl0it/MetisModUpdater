package pl.skidam.automodpack_core.platforms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;

class GitHubReleasesTest {
	@AfterEach
	void clearOverride() {
		GitHubReleases.overrideRepository(null, null);
	}

	@Test
	void bakedRepositoryIsConfigured() {
		assertTrue(GitHubReleases.configured());
		assertEquals("digitalexpl0it", GitHubReleases.owner());
		assertEquals("MetisModUpdater", GitHubReleases.repo());
	}

	@Test
	void unconfiguredRepositorySkipsTheLookup() {
		GitHubReleases.overrideRepository("", "");
		assertFalse(GitHubReleases.configured());
		assertNull(GitHubReleases.latestMetis());
	}

	@Test
	void fixturePicksTheLatestMetisAssetAndIgnoresOfficialTags() {
		JsonArray releases = parse(
				"""
						[
						  {"tag_name":"v5.0.0","draft":false,"assets":[{"name":"automodpack-5.0.0.jar","browser_download_url":"https://example/official.jar","size":12}]},
						  {"tag_name":"v5.0.0-rc.11","draft":false,"assets":[{"name":"automodpack-5.0.0-rc.11.jar","browser_download_url":"https://example/rc.jar","size":12}]},
						  {"tag_name":"v5.0.0-metis.1","draft":false,"assets":[{"name":"automodpack-5.0.0-metis.1.jar","browser_download_url":"https://example/metis1.jar","size":21}]},
						  {"tag_name":"v5.0.0-metis.2","draft":true,"assets":[{"name":"automodpack-5.0.0-metis.2.jar","browser_download_url":"https://example/draft.jar","size":22}]},
						  {"tag_name":"v5.0.0-metis.2","draft":false,"assets":[{"name":"notes.txt","browser_download_url":"https://example/notes.txt","size":4},{"name":"automodpack-5.0.0-metis.2.jar","browser_download_url":"https://example/metis2.jar","size":22}]}
						]
						""");
		GitHubReleases.Asset asset = GitHubReleases.selectLatest(releases);
		assertEquals("5.0.0-metis.2", asset.version());
		assertEquals("automodpack-5.0.0-metis.2.jar", asset.fileName());
		assertEquals("https://example/metis2.jar", asset.downloadUrl());
		assertEquals(22L, asset.fileSize());
	}

	@SuppressWarnings("deprecation")
	private static JsonArray parse(String json) {
		return new JsonParser().parse(json).getAsJsonArray();
	}
}
