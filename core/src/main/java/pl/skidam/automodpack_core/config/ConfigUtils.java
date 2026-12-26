package pl.skidam.automodpack_core.config;

import static pl.skidam.automodpack_core.storage.StoragePaths.SERVER_CONFIG_FILE;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import pl.skidam.automodpack_core.env.Environment;
import pl.skidam.automodpack_core.json.ConfigTools;

public class ConfigUtils {
	private static final Logger LOGGER = LogManager.getLogger(ConfigUtils.class);

	/** One completed server-config reload: whether hosting must restart. */
	public record ReloadedServerConfig(boolean connectionSettingsChanged) {}

	/** Reads, normalizes and saves the server config file, then swaps it into the running document. Empty when no file exists; throws when it cannot be read, parsed or saved, leaving the running document untouched. */
	public static Optional<ReloadedServerConfig> reloadServerConfig(Path serverConfigFile) {
		Optional<ServerConfigJsons.ServerConfigFieldsV3> read = TomlConfigs
				.read(serverConfigFile, ServerConfigJsons.ServerConfigFieldsV3.class);
		if (read.isEmpty()) return Optional.empty();
		ServerConfigJsons.ServerConfigFieldsV3 config = read.get();
		migrateFromServer(config);
		saveServerConfig(serverConfigFile, config);
		boolean connectionSettingsChanged = connectionRuntimeChanged(ServerConfigStore.current(), config);
		ServerConfigStore.install(config);
		return Optional.of(new ReloadedServerConfig(connectionSettingsChanged));
	}

	private static boolean connectionRuntimeChanged(
			ServerConfigJsons.ServerConfigFieldsV3 previous,
			ServerConfigJsons.ServerConfigFieldsV3 current) {
		return previous.connectionMode != current.connectionMode || previous.bindPort != current.bindPort
				|| previous.modpackHost != current.modpackHost
				|| previous.disableInternalTLS != current.disableInternalTLS
				|| previous.bandwidthLimit != current.bandwidthLimit
				|| previous.fallbackDownloads != current.fallbackDownloads
				|| !Objects.equals(previous.bindAddress, current.bindAddress);
	}

	public static ServerConfigJsons.ServerConfigFieldsV3 loadOrCreateServerConfig() {
		ServerConfigJsons.ServerConfigFieldsV3 config = TomlConfigs.readOrCreate(
				SERVER_CONFIG_FILE, ServerConfigJsons.ServerConfigFieldsV3.class,
				ServerConfigJsons.ServerConfigFieldsV3::new);
		if (migrateFromServer(config)) saveServerConfig(SERVER_CONFIG_FILE, config);
		else logCustomFromServer(config);
		return config;
	}

	/**
	 * Upgrades an unmodified previous factory {@code from-server} list. Returns true when the in-memory config changed.
	 */
	static boolean migrateFromServer(ServerConfigJsons.ServerConfigFieldsV3 config) {
		if (!ServerConfigJsons.migrateLegacyFactoryFromServer(config)) {
			logCustomFromServer(config);
			return false;
		}
		LOGGER.info(
				"Updated [groups.main] from-server to the current pack defaults so nested mods, datapacks, resource packs, and default configs ship with the pack");
		return true;
	}

	private static void logCustomFromServer(ServerConfigJsons.ServerConfigFieldsV3 config) {
		List<String> missing = ServerConfigJsons.missingFactoryFromServerRules(config);
		if (missing.isEmpty()) return;
		LOGGER.info(
				"[groups.main] from-server is customized, so pack defaults were not applied. Add these rules to ship the same required content: {}",
				missing);
	}

	/** Saves by reconciliation: the admin's comments and layout survive; only real value changes splice. */
	private static void saveServerConfig(Path serverConfigFile, ServerConfigJsons.ServerConfigFieldsV3 config) {
		try {
			TomlConfigs.save(serverConfigFile, config, ServerConfigJsons.ServerConfigFieldsV3.class);
		} catch (IOException e) {
			throw new ConfigTools.ConfigException("Failed to save server configuration", e);
		}
	}

	/**
	 * Loaders the login handshake accepts: this server's loader while version sync is advertised, or null (any loader)
	 * when it is not.
	 */
	public static Set<String> acceptedLoaders(ServerConfigJsons.ServerConfigFieldsV3 config) {
		if (config != null && !config.advertiseVersionsToSync) return null;
		String loader = Environment.current().loader();
		return loader == null || loader.isBlank() ? null : Set.of(loader);
	}
}
