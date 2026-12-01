package org.Cry_Legende.sHDisplayEnhanced.config;

import org.Cry_Legende.sHDisplayEnhanced.NomsJeu;
import org.Cry_Legende.sHDisplayEnhanced.SHDisplayEnhanced;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

public class ConfigManager {

    private final SHDisplayEnhanced plugin;

    // Messages
    private String noPermissionMessage;
    private String playerOnlyMessage;
    private String reloadMessage;

    // GUI Items & Settings
    private Sound clickSound;
    private String mainMenuTitle;
    private ItemStack fillerItem;
    private ItemStack accentItem;
    private ItemStack noCollectionsItem;
    private ItemStack backButton;
    private ItemStack lockedItem;
    private String lockedItemName;
    private List<String> lockedItemLore;
    private List<String> unlockedLore;
    private ItemStack rewardInfoItem;
    private ItemStack shopInfoItem;
    private NamespacedKey identifierKey;

    public ConfigManager(SHDisplayEnhanced plugin) {
        this.plugin = plugin;
    }

    public void load() {
        FileConfiguration config = plugin.getConfig();

        noPermissionMessage = plugin.message("no_permission");
        playerOnlyMessage = plugin.message("player_only");
        reloadMessage = plugin.message("reload");

        clickSound = sound(config.getString("gui.click_sound", "UI_BUTTON_CLICK"));
        if (clickSound == null) {
            plugin.getLogger().warning("Le son '" + config.getString("gui.click_sound") + "' n'est pas valide. Utilisation de UI_BUTTON_CLICK par défaut.");
            clickSound = Sound.UI_BUTTON_CLICK;
        }
        // Un son inconnu (faute de frappe, son renommé par une mise à jour du jeu) est signalé une fois ici ; au moment
        // de le jouer, le son par défaut le remplace sans rien écrire.
        ConfigurationSection sounds = config.getConfigurationSection("sons");
        if (sounds != null) {
            for (String key : sounds.getKeys(false)) {
                String raw = sounds.getString(key);
                if (raw != null && !raw.isBlank() && !raw.trim().equalsIgnoreCase("none")) {
                    NomsJeu.son(raw.split(";")[0], plugin.getLogger(), "config.yml, sons." + key);
                }
            }
        }

        mainMenuTitle = loadString(config, "gui.main_menu.title", "&8&lMenu &8| Décorations");
        fillerItem = createItemFromConfig(config.getConfigurationSection("gui.filler_item"));
        // Sans section, ou avec un matériau vide ou AIR : pas de vitres d'accent
        ConfigurationSection accentSection = config.getConfigurationSection("gui.accent_item");
        Material accentMaterial = accentSection == null ? null : Material.matchMaterial(accentSection.getString("material", ""));
        accentItem = accentMaterial == null || accentMaterial.isAir() ? null : createItemFromConfig(accentSection);
        noCollectionsItem = createItemFromConfig(config.getConfigurationSection("gui.no_collections_item"));
        backButton = createItemFromConfig(config.getConfigurationSection("gui.navigation.back_button"));
        lockedItem = createItemFromConfig(config.getConfigurationSection("gui.collection.locked_item"));
        rewardInfoItem = createItemFromConfig(config.getConfigurationSection("gui.collection.reward_info_item"));
        shopInfoItem = createItemFromConfig(config.getConfigurationSection("gui.shop_info_item"));

        String rawKey = config.getString("objets.cle-identifiant", "blockdisplaycreator:custom-block-material");
        identifierKey = rawKey == null || rawKey.isBlank() ? null : NamespacedKey.fromString(rawKey.trim().toLowerCase(Locale.ROOT));
        if (rawKey != null && !rawKey.isBlank() && identifierKey == null) {
            plugin.getLogger().warning("objets.cle-identifiant '" + rawKey + "' n'est pas une clé valide (espace:nom) : décorations reconnues à leur nom et leur description.");
        }

        lockedItemName = config.getString("gui.collection.locked_item.name", "&cDécoration Verrouillée");
        lockedItemLore = config.getStringList("gui.collection.locked_item.lore");
        unlockedLore = config.getStringList("gui.collection.unlocked_lore");
    }

    private ItemStack createItemFromConfig(ConfigurationSection section) {
        return createItemFromConfig(section, Map.of());
    }

    /** Objet de menu lu en config, chaque variable de 'values' remplacée dans son nom et sa description. */
    private ItemStack createItemFromConfig(ConfigurationSection section, Map<String, String> values) {
        if (section == null) {
            ItemStack errorItem = new ItemStack(Material.BARRIER);
            ItemMeta meta = errorItem.getItemMeta();
            if (meta != null) meta.setDisplayName("§cErreur de Config");
            errorItem.setItemMeta(meta);
            return errorItem;
        }
        try {
            Material material = Material.matchMaterial(section.getString("material", "STONE"));
            ItemStack item = new ItemStack(material != null ? material : Material.STONE);
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                if (section.isSet("name")) {
                    meta.setDisplayName(ChatColor.translateAlternateColorCodes('&', fill(section.getString("name"), values)));
                }
                if (section.isSet("lore")) {
                    // une ligne faite d'une seule variable vide disparaît
                    List<String> lore = section.getStringList("lore").stream()
                        .filter(line -> !(values.containsKey(line.trim()) && values.get(line.trim()).isEmpty()))
                        .map(line -> ChatColor.translateAlternateColorCodes('&', fill(line, values)))
                        .collect(Collectors.toList());
                    meta.setLore(withoutDoubleBlanks(lore));
                }
                if (section.getBoolean("glint", false)) {
                    meta.setEnchantmentGlintOverride(true);
                }
                // nombre affiché sur l'objet (1 à 99), variables comprises
                int amount = amount(section.getString("amount"), values);
                if (amount > item.getType().getMaxStackSize()) {
                    meta.setMaxStackSize(amount);
                }
                item.setItemMeta(meta);
                item.setAmount(amount);
            }
            return item;
        } catch (Exception e) {
            plugin.getLogger().warning("Erreur lors de la création d'un item depuis la config: " + section.getCurrentPath());
            e.printStackTrace();
            return new ItemStack(Material.BARRIER, 1);
        }
    }

    /** Nombre de la clé 'amount' d'un objet de menu, variables remplacées : de 1 à 99, 1 si absent ou illisible. */
    private static int amount(String raw, Map<String, String> values) {
        if (raw == null || raw.isBlank()) return 1;
        try {
            return Math.max(1, Math.min(99, Integer.parseInt(ChatColor.stripColor(fill(raw, values)).trim())));
        } catch (NumberFormatException e) {
            return 1;
        }
    }

    /** Description sans deux lignes vides de suite (une ligne retirée entre deux lignes vides n'en laisse qu'une). */
    public static List<String> withoutDoubleBlanks(List<String> lore) {
        List<String> out = new java.util.ArrayList<>(lore.size());
        for (String line : lore) {
            boolean blank = ChatColor.stripColor(line).isBlank();
            if (blank && !out.isEmpty() && ChatColor.stripColor(out.get(out.size() - 1)).isBlank()) continue;
            out.add(line);
        }
        return out;
    }

    private static String fill(String text, Map<String, String> values) {
        for (Map.Entry<String, String> entry : values.entrySet()) {
            text = text.replace(entry.getKey(), entry.getValue());
        }
        return text;
    }

    /** Objet de menu à ce chemin de config.yml (gui.*), variables remplacées. */
    public ItemStack item(String path, Map<String, String> values) {
        return createItemFromConfig(plugin.getConfig().getConfigurationSection(path), values);
    }

    public int slot(String path, int def) {
        return plugin.getConfig().getInt(path + ".slot", def);
    }

    /** Texte de config.yml avec ses couleurs. */
    public String text(String path, String def) {
        return ChatColor.translateAlternateColorCodes('&', plugin.getConfig().getString(path, def));
    }

    /** « 1 décoration », « 3 décorations » : nombre et mot de mots.<mot> (singulier, pluriel). */
    public String count(long n, String word) {
        List<String> forms = plugin.getConfig().getStringList("mots." + word);
        String one = forms.isEmpty() ? word : forms.get(0);
        String many = forms.size() > 1 ? forms.get(1) : one;
        return n + " " + (n > 1 ? many : one);
    }

    /** Son sons.<cle> du config.yml (NOM;volume;hauteur : seul le nom compte ici), ou celui donné si la clé manque ou ne désigne aucun son. */
    public Sound sound(String key, Sound def) {
        String raw = plugin.getConfig().getString("sons." + key);
        Sound found = sound(raw == null ? null : raw.split(";")[0]);
        return found == null ? def : found;
    }

    /**
     * Joue au joueur le son sons.<cle>, au format NOM;volume;hauteur (NOM seul : volume et hauteur à 1).
     * Une clé vide ou none ne joue rien.
     */
    public void play(org.bukkit.entity.Player player, String key, Sound def) {
        String raw = plugin.getConfig().getString("sons." + key);
        if (raw != null && (raw.isBlank() || raw.trim().equalsIgnoreCase("none"))) return;
        float volume = 1f;
        float pitch = 1f;
        if (raw != null) {
            String[] parts = raw.split(";");
            try {
                if (parts.length > 1) volume = Float.parseFloat(parts[1].trim());
                if (parts.length > 2) pitch = Float.parseFloat(parts[2].trim());
            } catch (NumberFormatException e) {
                plugin.getLogger().warning("Volume ou hauteur illisible pour sons." + key + " : " + raw);
                volume = 1f;
                pitch = 1f;
            }
        }
        player.playSound(player.getLocation(), sound(key, def), volume, pitch);
    }

    /** Clé de données que porte l'objet d'une décoration (son identifiant), ou null. */
    public NamespacedKey getIdentifierKey() {
        return identifierKey;
    }

    /** Son lu en config : ancien nom (ENTITY_PLAYER_LEVELUP) ou clé (minecraft:entity.player.levelup), null si inconnu. */
    public static Sound sound(String raw) {
        return NomsJeu.son(raw, null, null);
    }

    private String loadString(FileConfiguration config, String path, String defaultValue) {
        return ChatColor.translateAlternateColorCodes('&', config.getString(path, defaultValue));
    }

    // --- Getters ---
    public String getNoPermissionMessage() {
        return noPermissionMessage;
    }

    public String getPlayerOnlyMessage() {
        return playerOnlyMessage;
    }

    public String getReloadMessage() {
        return reloadMessage;
    }

    public Sound getClickSound() {
        return clickSound;
    }

    public String getMainMenuTitle() {
        return mainMenuTitle;
    }

    public ItemStack getFillerItem() {
        return fillerItem.clone();
    }

    /** Vitre d'accent (gui.accent_item), ou null : aucune. */
    public ItemStack getAccentItem() {
        return accentItem == null ? null : accentItem.clone();
    }

    public ItemStack getNoCollectionsItem() {
        return noCollectionsItem.clone();
    }

    public ItemStack getBackButton() {
        return backButton.clone();
    }

    public ItemStack getLockedItem() {
        return lockedItem.clone();
    }

    public ItemStack getRewardInfoItem() {
        return rewardInfoItem.clone();
    }

    public ItemStack getShopInfoItem() {
        return shopInfoItem.clone();
    }

    public String getLockedItemName() {
        return lockedItemName;
    }

    public List<String> getLockedItemLore() {
        return Collections.unmodifiableList(lockedItemLore);
    }

    public List<String> getUnlockedLore() {
        return Collections.unmodifiableList(unlockedLore);
    }

    public ItemStack getMenuItem(String key) {
        return createItemFromConfig(plugin.getConfig().getConfigurationSection("gui.main_menu.items." + key));
    }

    public int getMenuItemSlot(String key) {
        return plugin.getConfig().getInt("gui.main_menu.items." + key + ".slot", 0);
    }
}
