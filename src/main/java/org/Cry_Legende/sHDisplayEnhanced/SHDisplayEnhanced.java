package org.Cry_Legende.sHDisplayEnhanced;

import org.Cry_Legende.sHDisplayEnhanced.commands.AdminCommand;
import org.Cry_Legende.sHDisplayEnhanced.commands.CollectionsCommand;
import org.Cry_Legende.sHDisplayEnhanced.config.ConfigManager;
import org.Cry_Legende.sHDisplayEnhanced.gui.GUIListener;
import org.Cry_Legende.sHDisplayEnhanced.listeners.PlayerConnectionListener;
import org.Cry_Legende.sHDisplayEnhanced.managers.CollectionManager;
import org.Cry_Legende.sHDisplayEnhanced.managers.FusionManager;
import org.Cry_Legende.sHDisplayEnhanced.managers.PalierManager;
import org.Cry_Legende.sHDisplayEnhanced.managers.PlayerManager;
import org.Cry_Legende.sHDisplayEnhanced.managers.ShopManager;
import org.Cry_Legende.sHDisplayEnhanced.model.Collection;
import org.Cry_Legende.sHDisplayEnhanced.network.DisplayDatabase;
import org.Cry_Legende.sHDisplayEnhanced.network.NetBus;
import org.Cry_Legende.sHDisplayEnhanced.network.NetworkDisplay;
import org.Cry_Legende.sHDisplayEnhanced.network.ShNetworkBus;
import org.Cry_Legende.sHDisplayEnhanced.storage.DatabaseManager;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Sound;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.logging.Level;

public final class SHDisplayEnhanced extends JavaPlugin {

    private static SHDisplayEnhanced instance;

    /**
     * Sections de contenu de config.yml : leurs clés sont des entrées du serveur (paliers, boutons du menu, rangs), les
     * exemples du jar n'y sont jamais recopiés.
     */
    private static final String[] CONFIG_CONTENTS = {
        "paliers.liste", "gui.main_menu.items", "fusion.nombre-par-rang", "gui.rangs", "gui.collection.sources"};

    /** config.yml lu par FichierConfig (rendu par getConfig()). */
    private volatile YamlConfiguration settings;

    private ConfigManager configManager;
    private CollectionManager collectionManager;
    private ShopManager shopManager;
    private DatabaseManager databaseManager;
    private PlayerManager playerManager;
    private FusionManager fusionManager;
    private PalierManager palierManager;
    private volatile FileConfiguration messages;
    private String networkSettingsAtStart = "";
    // Non nul seulement avec SHNetwork : décorations et récompenses de séries dans la base partagée
    private NetworkDisplay network;

    @Override
    public void onEnable() {
        instance = this;

        loadConfigurations();
        networkSettingsAtStart = networkSettings();
        this.databaseManager = new DatabaseManager(this);
        this.databaseManager.connect();
        this.collectionManager = new CollectionManager(this);
        this.shopManager = new ShopManager(this);
        this.playerManager = new PlayerManager(this);
        this.fusionManager = new FusionManager(this);
        this.palierManager = new PalierManager(this);
        this.collectionManager.loadCollections();
        this.shopManager.loadShopItems();
        this.palierManager.load();
        enableNetwork();
        registerCommands();
        registerListeners();

        // Joueurs déjà en ligne (chargement à chaud) : leurs décorations sont relues
        for (Player player : Bukkit.getOnlinePlayers()) {
            playerManager.loadPlayerData(player.getUniqueId());
        }
    }

    @Override
    public void onDisable() {
        // un menu resté ouvert ne serait plus protégé une fois le plugin arrêté
        org.Cry_Legende.sHDisplayEnhanced.gui.AbstractGUI.closeAll();
        if (playerManager != null) {
            for (Player player : Bukkit.getOnlinePlayers()) {
                playerManager.savePlayerDataSync(player.getUniqueId());
            }
        }

        if (network != null) {
            network.close();
        }
        if (databaseManager != null) {
            databaseManager.disconnect();
        }
    }

    /**
     * Passe en mode réseau si SHNetwork est installé et 'reseau.actif' est vrai. Les classes qui touchent à SHNetwork
     * ne sont résolues qu'ici : sans lui, rien n'est chargé et le plugin garde son fonctionnement d'origine.
     */
    private void enableNetwork() {
        if (!getConfig().getBoolean("reseau.actif", true)) return;
        if (!Bukkit.getPluginManager().isPluginEnabled("SHNetwork")) return;
        DisplayDatabase db = null;
        try {
            NetBus bus = ShNetworkBus.open();
            db = new DisplayDatabase(
                getConfig().getString("reseau.base-de-donnees.url"),
                getConfig().getString("reseau.base-de-donnees.utilisateur"),
                getConfig().getString("reseau.base-de-donnees.mot-de-passe"),
                Math.max(250, getConfig().getInt("reseau.base-de-donnees.delai-ms", 3000)));
            NetworkDisplay display = new NetworkDisplay(this, bus, db);
            network = display;
            playerManager.enableNetwork(display);
            display.start();
            getLogger().info("SHNetwork détecté : décorations et récompenses de séries dans la base partagée entre les serveurs.");
        } catch (RuntimeException | LinkageError e) {
            network = null;
            playerManager.enableNetwork(null);
            if (db != null) db.close();
            getLogger().log(Level.SEVERE, "SHNetwork présent mais inutilisable, décorations dans la base de ce serveur : " + e);
        }
    }

    /** Message de messages.yml avec ses codes couleur ; un texte absent du fichier du serveur vient du jar. */
    public String message(String key) {
        String text = messages.getString(key);
        return ChatColor.translateAlternateColorCodes('&', text == null ? "" : text);
    }

    @Override
    public FileConfiguration getConfig() {
        return settings != null ? settings : super.getConfig();
    }

    /** config.yml au démarrage : un fichier illisible donne les valeurs du jar, comme avant. */
    private void loadSettings() {
        try {
            settings = readSettings();
        } catch (IOException | InvalidConfigurationException e) {
            getLogger().log(Level.SEVERE, "config.yml illisible, valeurs du jar utilisées : " + describe(e));
            YamlConfiguration fallback = new YamlConfiguration();
            YamlConfiguration defaults = jarFile("config.yml");
            if (defaults != null) {
                fallback.setDefaults(defaults);
            }
            settings = fallback;
        }
    }

    /** Lit config.yml (une erreur de syntaxe est levée) et y ajoute les options nouvelles du jar. */
    private YamlConfiguration readSettings() throws IOException, InvalidConfigurationException {
        return FichierConfig.charger(this, "config.yml", CONFIG_CONTENTS);
    }

    private void loadMessages() {
        try {
            messages = readMessages();
        } catch (IOException | InvalidConfigurationException e) {
            getLogger().log(Level.SEVERE, "messages.yml illisible, textes du jar utilisés : " + describe(e));
            YamlConfiguration fallback = new YamlConfiguration();
            YamlConfiguration defaults = jarFile("messages.yml");
            if (defaults != null) {
                fallback.setDefaults(defaults);
            }
            messages = fallback;
        }
    }

    /**
     * Lit messages.yml en mode strict (une erreur de syntaxe est levée) et y ajoute les textes nouveaux du jar ; un texte
     * encore absent vient du fichier du jar.
     */
    private YamlConfiguration readMessages() throws IOException, InvalidConfigurationException {
        return FichierConfig.charger(this, "messages.yml");
    }

    private YamlConfiguration jarFile(String name) {
        try (InputStream in = getResource(name)) {
            return in == null ? null : YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException e) {
            getLogger().warning(name + " par défaut illisible : " + e.getMessage());
            return null;
        }
    }

    /** « fichier : erreur » sur une seule ligne (l'erreur de FichierConfig nomme déjà le fichier). */
    private static String named(String file, Exception e) {
        String text = describe(e);
        return text.startsWith(file + " : ") ? text : file + " : " + text;
    }

    /** Cause d'une erreur de lecture sur une seule ligne. */
    private static String describe(Exception e) {
        String text = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        text = text.replaceAll("\\s*\\R\\s*", " ").trim();
        return text.length() > 240 ? text.substring(0, 240) + "..." : text;
    }

    /** Série terminée par un joueur : son, titre et message qui nomment la récompense, puis ses commandes. */
    public void grantSeries(Player player, Collection collection) {
        configManager.play(player, "serie", Sound.UI_TOAST_CHALLENGE_COMPLETE);
        String rewards = String.join("&7, ", collection.getRewardDisplayLore());
        player.sendMessage(message("series_completed").replace("%collection%", collection.getDisplayName())
            .replace("%rewards%", ChatColor.translateAlternateColorCodes('&', rewards)));
        showTitle(player, "serie", java.util.Map.of("%collection%", collection.getDisplayName(),
            "%rewards%", ChatColor.translateAlternateColorCodes('&', rewards)));
        collection.executeRewardCommands(player);
    }

    /** Titre titres.<cle> (titre, sous-titre) à l'écran du joueur ; un titre vide n'affiche rien. */
    public void showTitle(Player player, String key, java.util.Map<String, String> values) {
        String title = getConfig().getString("titres." + key + ".titre", "");
        String subtitle = getConfig().getString("titres." + key + ".sous-titre", "");
        if (title.isEmpty() && subtitle.isEmpty()) return;
        for (java.util.Map.Entry<String, String> value : values.entrySet()) {
            title = title.replace(value.getKey(), value.getValue());
            subtitle = subtitle.replace(value.getKey(), value.getValue());
        }
        player.sendTitle(ChatColor.translateAlternateColorCodes('&', title), ChatColor.translateAlternateColorCodes('&', subtitle),
            Math.max(0, getConfig().getInt("titres.apparition-ticks", 10)), Math.max(20, getConfig().getInt("titres.duree-ticks", 50)),
            Math.max(0, getConfig().getInt("titres.disparition-ticks", 15)));
    }

    public NetworkDisplay getNetwork() {
        return network;
    }

    private void loadConfigurations() {
        loadSettings();
        File collectionsDir = new File(getDataFolder(), "collections");
        if (!collectionsDir.exists()) {
            collectionsDir.mkdirs();
        }
        File shopFile = new File(getDataFolder(), "shop.yml");
        if (!shopFile.exists()) {
            saveResource("shop.yml", false);
        }
        loadMessages();
        this.configManager = new ConfigManager(this);
        this.configManager.load();
    }

    private void registerCommands() {
        getCommand("deco").setExecutor(new CollectionsCommand(this));
        PluginCommand adminCommand = getCommand("shdisplayenhanced");
        if (adminCommand != null) {
            AdminCommand admin = new AdminCommand(this);
            adminCommand.setExecutor(admin);
            adminCommand.setTabCompleter(admin);
        }
    }

    private void registerListeners() {
        getServer().getPluginManager().registerEvents(new GUIListener(), this);
        getServer().getPluginManager().registerEvents(new PlayerConnectionListener(this), this);
    }

    /**
     * Relit config.yml, messages.yml, shop.yml et chaque série de collections/. Renvoie null si tout est lu, sinon
     * « fichier : erreur » : rien n'est alors rechargé et l'ancienne configuration reste en mémoire. Les décorations des
     * joueurs (playerdata.db ou base partagée) ne sont jamais touchées. La section 'reseau' n'est pas relue à chaud.
     */
    public String reloadAll() {
        List<File> files = new ArrayList<>();
        files.add(new File(getDataFolder(), "config.yml"));
        files.add(new File(getDataFolder(), "shop.yml"));
        File collectionsDir = new File(getDataFolder(), "collections");
        files.addAll(CollectionManager.seriesFiles(collectionsDir));
        for (File file : files) {
            if (!file.exists()) {
                continue;
            }
            try {
                new YamlConfiguration().load(file);
            } catch (IOException | InvalidConfigurationException e) {
                String name = file.getParentFile().equals(getDataFolder()) ? file.getName()
                    : "collections/" + CollectionManager.relativeName(collectionsDir, file);
                return name + " : " + describe(e);
            }
        }
        YamlConfiguration loadedMessages;
        try {
            loadedMessages = readMessages();
        } catch (IOException | InvalidConfigurationException e) {
            return named("messages.yml", e);
        }
        YamlConfiguration loadedSettings;
        try {
            loadedSettings = readSettings();
        } catch (IOException | InvalidConfigurationException e) {
            return named("config.yml", e);
        }

        // Sauvegarde des données avant de recharger pour ne rien perdre
        for (Player player : Bukkit.getOnlinePlayers()) {
            playerManager.savePlayerDataSync(player.getUniqueId());
        }

        settings = loadedSettings;
        messages = loadedMessages;
        configManager.load();
        collectionManager.loadCollections();
        shopManager.loadShopItems();
        palierManager.load();

        // Recharge les données pour les joueurs en ligne après avoir tout rechargé
        for (Player player : Bukkit.getOnlinePlayers()) {
            playerManager.loadPlayerData(player.getUniqueId());
        }
        return null;
    }

    /** Contenu de la section 'reseau' du config.yml, pour savoir si elle a changé depuis le démarrage. */
    private String networkSettings() {
        ConfigurationSection section = getConfig().getConfigurationSection("reseau");
        return section == null ? "" : section.getValues(true).toString();
    }

    /** Vrai quand la section 'reseau' n'est plus celle du démarrage : elle ne compte qu'après un redémarrage. */
    public boolean networkSettingsChanged() {
        return !networkSettings().equals(networkSettingsAtStart);
    }

    // --- Getters ---
    public static SHDisplayEnhanced getInstance() {
        return instance;
    }

    public ConfigManager getConfigManager() {
        return configManager;
    }

    public CollectionManager getCollectionManager() {
        return collectionManager;
    }

    public ShopManager getShopManager() {
        return shopManager;
    }

    public DatabaseManager getDatabaseManager() {
        return databaseManager;
    }

    public PlayerManager getPlayerManager() {
        return playerManager;
    }

    public FusionManager getFusionManager() {
        return fusionManager;
    }

    public PalierManager getPalierManager() {
        return palierManager;
    }
}
