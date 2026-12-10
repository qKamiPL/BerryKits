package pl.berrysmp.berrykits;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public final class BerryKitsPlugin extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {

    private static final List<Integer> ALLOWED_GUI_SIZES = List.of(27, 36, 45, 54);
    private static final Pattern DURATION_PATTERN =
            Pattern.compile("^(\\d+)([smhd]?)$", Pattern.CASE_INSENSITIVE);

    private File kitsFile;
    private File cooldownsFile;
    private FileConfiguration kits;
    private FileConfiguration cooldowns;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadStorage();
        registerKitPermissions();

        if (getCommand("kit") == null) {
            getLogger().severe("Nie znaleziono komendy /kit w plugin.yml!");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        getCommand("kit").setExecutor(this);
        getCommand("kit").setTabCompleter(this);
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("BerryKits 1.0.0 został włączony. Liczba kitów: " + getKitNames().size());
    }

    private void loadStorage() {
        if (!getDataFolder().exists() && !getDataFolder().mkdirs()) {
            getLogger().severe("Nie można utworzyć folderu pluginu!");
        }

        kitsFile = new File(getDataFolder(), "kits.yml");
        cooldownsFile = new File(getDataFolder(), "cooldowns.yml");

        if (!kitsFile.exists()) saveResource("kits.yml", false);
        if (!cooldownsFile.exists()) {
            try {
                if (!cooldownsFile.createNewFile()) {
                    getLogger().warning("Nie udało się utworzyć cooldowns.yml");
                }
            } catch (IOException exception) {
                getLogger().severe("Nie można utworzyć cooldowns.yml: " + exception.getMessage());
            }
        }

        kits = YamlConfiguration.loadConfiguration(kitsFile);
        cooldowns = YamlConfiguration.loadConfiguration(cooldownsFile);
    }

    private void registerKitPermissions() {
        ConfigurationSection section = kits.getConfigurationSection("kits");
        if (section == null) return;

        for (String kitName : section.getKeys(false)) {
            String permission = kits.getString("kits." + kitName + ".permission", getKitPermission(kitName));
            if (Bukkit.getPluginManager().getPermission(permission) == null) {
                Bukkit.getPluginManager().addPermission(new Permission(permission, PermissionDefault.OP));
            }
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            if (!(sender instanceof Player player)) {
                send(sender, "players-only");
                return true;
            }
            if (!hasPermission(sender, "berrykits.use")) return true;
            openKitGui(player, 0);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);

        if (sub.equals("create")) {
            if (!hasPermission(sender, "berrykits.admin")) return true;
            if (!(sender instanceof Player player)) {
                send(sender, "players-only");
                return true;
            }
            if (args.length < 2 || args.length > 3) return usage(sender);

            String name = normalizeKitName(args[1]);
            if (!isValidKitName(name)) {
                send(sender, "invalid-name");
                return true;
            }
            if (kits.contains("kits." + name)) {
                send(sender, "kit-exists");
                return true;
            }

            long cooldownSeconds = 0L;
            if (args.length == 3) {
                Long parsed = parseDuration(args[2]);
                if (parsed == null) {
                    send(sender, "invalid-duration");
                    return true;
                }
                cooldownSeconds = parsed;
            }
            createKit(player, name, cooldownSeconds);
            return true;
        }

        if (sub.equals("delete")) {
            if (!hasPermission(sender, "berrykits.admin")) return true;
            if (args.length != 2) return usage(sender);
            String name = normalizeKitName(args[1]);
            if (!kits.contains("kits." + name)) {
                send(sender, "kit-not-found", "{kit}", name);
                return true;
            }
            kits.set("kits." + name, null);
            saveKits();
            send(sender, "kit-deleted", "{kit}", name);
            return true;
        }

        if (sub.equals("setcooldown")) {
            if (!hasPermission(sender, "berrykits.admin")) return true;
            if (args.length != 3) return usage(sender);
            String name = normalizeKitName(args[1]);
            if (!kits.contains("kits." + name)) {
                send(sender, "kit-not-found", "{kit}", name);
                return true;
            }
            Long seconds = parseDuration(args[2]);
            if (seconds == null) {
                send(sender, "invalid-duration");
                return true;
            }
            kits.set("kits." + name + ".cooldown-seconds", seconds);
            saveKits();
            send(sender, "cooldown-updated", "{kit}", name, "{time}", formatDuration(seconds));
            return true;
        }

        if (sub.equals("permission")) {
            if (!hasPermission(sender, "berrykits.admin")) return true;
            if (args.length != 3) return usage(sender);
            String name = normalizeKitName(args[1]);
            if (!kits.contains("kits." + name)) {
                send(sender, "kit-not-found", "{kit}", name);
                return true;
            }
            String permission = args[2].toLowerCase(Locale.ROOT);
            if (!permission.matches("[a-z0-9._-]+")) {
                send(sender, "invalid-name");
                return true;
            }
            kits.set("kits." + name + ".permission", permission);
            saveKits();
            if (Bukkit.getPluginManager().getPermission(permission) == null) {
                Bukkit.getPluginManager().addPermission(new Permission(permission, PermissionDefault.OP));
            }
            send(sender, "permission-updated", "{kit}", name, "{permission}", permission);
            return true;
        }

        if (sub.equals("icon")) {
            if (!hasPermission(sender, "berrykits.admin")) return true;
            if (args.length != 3) return usage(sender);
            String name = normalizeKitName(args[1]);
            if (!kits.contains("kits." + name)) {
                send(sender, "kit-not-found", "{kit}", name);
                return true;
            }
            Material material = Material.matchMaterial(args[2]);
            if (material == null || !material.isItem()) {
                send(sender, "invalid-material");
                return true;
            }
            kits.set("kits." + name + ".icon", material.name());
            saveKits();
            send(sender, "icon-updated", "{kit}", name, "{material}", material.name());
            return true;
        }

        if (sub.equals("setslot")) {
            if (!hasPermission(sender, "berrykits.admin")) return true;
            if (args.length != 3) return usage(sender);
            String name = normalizeKitName(args[1]);
            if (!kits.contains("kits." + name)) {
                send(sender, "kit-not-found", "{kit}", name);
                return true;
            }
            int slot;
            try {
                slot = Integer.parseInt(args[2]);
            } catch (NumberFormatException exception) {
                send(sender, "invalid-slot", "{max}", String.valueOf(getGuiSize() - 10));
                return true;
            }
            int kitsPerPage = getGuiSize() - 9;
            if (slot < 0 || slot >= kitsPerPage) {
                send(sender, "invalid-slot", "{max}", String.valueOf(kitsPerPage - 1));
                return true;
            }
            kits.set("kits." + name + ".slot", slot);
            saveKits();
            send(sender, "slot-updated", "{kit}", name, "{slot}", String.valueOf(slot));
            return true;
        }

        if (sub.equals("setsize")) {
            if (!hasPermission(sender, "berrykits.admin")) return true;
            if (args.length != 2) return usage(sender);
            int size;
            try {
                size = Integer.parseInt(args[1]);
            } catch (NumberFormatException exception) {
                send(sender, "invalid-gui-size");
                return true;
            }
            if (!ALLOWED_GUI_SIZES.contains(size)) {
                send(sender, "invalid-gui-size");
                return true;
            }
            getConfig().set("settings.gui-size", size);
            saveConfig();
            send(sender, "gui-size-updated", "{size}", String.valueOf(size));
            return true;
        }

        if (sub.equals("give")) {
            if (!hasPermission(sender, "berrykits.admin")) return true;
            if (args.length != 3) return usage(sender);
            Player target = Bukkit.getPlayerExact(args[1]);
            if (target == null) {
                send(sender, "player-not-found", "{player}", args[1]);
                return true;
            }
            String name = normalizeKitName(args[2]);
            if (!kits.contains("kits." + name)) {
                send(sender, "kit-not-found", "{kit}", name);
                return true;
            }
            giveKit(target, name);
            send(sender, "kit-given", "{kit}", name, "{player}", target.getName());
            send(target, "kit-given-by-admin", "{kit}", name);
            return true;
        }

        if (sub.equals("reload")) {
            if (!hasPermission(sender, "berrykits.admin")) return true;
            reloadConfig();
            loadStorage();
            registerKitPermissions();
            send(sender, "reloaded");
            return true;
        }

        if (args.length == 1) {
            if (!(sender instanceof Player player)) {
                send(sender, "players-only");
                return true;
            }
            if (!hasPermission(sender, "berrykits.use")) return true;
            claimKit(player, normalizeKitName(args[0]));
            return true;
        }

        return usage(sender);
    }

    private void createKit(Player player, String name, long cooldownSeconds) {
        String path = "kits." + name;

        List<ItemStack> contents = Arrays.stream(player.getInventory().getStorageContents())
                .filter(item -> item != null && !item.getType().isAir())
                .map(ItemStack::clone)
                .toList();

        ItemStack[] armor = player.getInventory().getArmorContents();
        ItemStack offhand = player.getInventory().getItemInOffHand();

        kits.set(path + ".display-name", "&a" + name);
        kits.set(path + ".icon", getConfig().getString("settings.default-icon", "CHEST"));
        kits.set(path + ".cooldown-seconds", cooldownSeconds);
        kits.set(path + ".permission", getKitPermission(name));
        kits.set(path + ".items", contents);
        kits.set(path + ".armor", null);

        for (int slot = 0; slot < armor.length; slot++) {
            ItemStack armorItem = armor[slot];
            if (armorItem != null && !armorItem.getType().isAir()) {
                kits.set(path + ".armor." + slot, armorItem.clone());
            }
        }

        kits.set(path + ".offhand",
                offhand == null || offhand.getType().isAir() ? null : offhand.clone());
        saveKits();

        String permission = getKitPermission(name);
        if (Bukkit.getPluginManager().getPermission(permission) == null) {
            Bukkit.getPluginManager().addPermission(new Permission(permission, PermissionDefault.OP));
        }
        send(player, "kit-created", "{kit}", name);
    }

    private void claimKit(Player player, String name) {
        if (!kits.contains("kits." + name)) {
            send(player, "kit-not-found", "{kit}", name);
            return;
        }

        String path = "kits." + name;
        String permission = kits.getString(path + ".permission", getKitPermission(name));
        if (!player.hasPermission(permission)) {
            send(player, "no-permission");
            return;
        }

        long cooldownSeconds = Math.max(0L, kits.getLong(path + ".cooldown-seconds", 0L));
        long availableAt = cooldowns.getLong(player.getUniqueId() + "." + name, 0L);

        if (!player.hasPermission("berrykits.bypasscooldown") && cooldownSeconds > 0) {
            long remainingMillis = availableAt - System.currentTimeMillis();
            if (remainingMillis > 0) {
                send(player, "cooldown", "{time}", formatDuration((remainingMillis + 999L) / 1000L));
                return;
            }
        }

        giveKit(player, name);

        if (!player.hasPermission("berrykits.bypasscooldown") && cooldownSeconds > 0) {
            long nextAvailable = System.currentTimeMillis() + cooldownSeconds * 1000L;
            cooldowns.set(player.getUniqueId() + "." + name, nextAvailable);
            saveCooldowns();
        }

        send(player, "kit-received", "{kit}", name);
    }

    private void giveKit(Player player, String name) {
        String path = "kits." + name;
        List<?> items = kits.getList(path + ".items", List.of());
        ConfigurationSection armorSection = kits.getConfigurationSection(path + ".armor");

        List<ItemStack> leftovers = new ArrayList<>();
        for (Object value : items) {
            if (value instanceof ItemStack item && !item.getType().isAir()) {
                leftovers.addAll(player.getInventory().addItem(item.clone()).values());
            }
        }

        if (armorSection != null) {
            ItemStack[] currentArmor = player.getInventory().getArmorContents();
            for (int slot = 0; slot < currentArmor.length; slot++) {
                ItemStack armorItem = kits.getItemStack(path + ".armor." + slot);
                if (armorItem == null || armorItem.getType().isAir()) continue;

                if (currentArmor[slot] == null || currentArmor[slot].getType().isAir()) {
                    currentArmor[slot] = armorItem.clone();
                } else {
                    leftovers.addAll(player.getInventory().addItem(armorItem.clone()).values());
                }
            }
            player.getInventory().setArmorContents(currentArmor);
        }

        ItemStack offhandKitItem = kits.getItemStack(path + ".offhand");
        if (offhandKitItem != null && !offhandKitItem.getType().isAir()) {
            ItemStack currentOffhand = player.getInventory().getItemInOffHand();
            if (currentOffhand == null || currentOffhand.getType().isAir()) {
                player.getInventory().setItemInOffHand(offhandKitItem.clone());
            } else {
                leftovers.addAll(player.getInventory().addItem(offhandKitItem.clone()).values());
            }
        }

        if (!leftovers.isEmpty()) {
            leftovers.forEach(item -> player.getWorld().dropItemNaturally(player.getLocation(), item));
            send(player, "overflow-dropped");
        }
    }

    private int getGuiSize() {
        int configured = getConfig().getInt("settings.gui-size", 54);
        return ALLOWED_GUI_SIZES.contains(configured) ? configured : 54;
    }

    private int findFreeKitSlot(Map<Integer, String> occupied, int kitsPerPage) {
        for (int slot = 0; slot < kitsPerPage; slot++) {
            if (!occupied.containsKey(slot)) return slot;
        }
        return -1;
    }

    private void openKitGui(Player player, int page) {
        List<String> names = getKitNames();
        if (names.isEmpty()) {
            send(player, "no-kits");
            return;
        }

        int guiSize = getGuiSize();
        int kitsPerPage = guiSize - 9;
        int maxPage = Math.max(0, (names.size() - 1) / kitsPerPage);
        int safePage = Math.max(0, Math.min(page, maxPage));
        KitMenuHolder holder = new KitMenuHolder(safePage, guiSize);
        String title = color(getConfig().getString("settings.gui-title", "&8BerryKits &7» &fWybierz kit"));
        Inventory inventory = Bukkit.createInventory(holder, guiSize, title);
        holder.setInventory(inventory);

        ItemStack filler = menuItem(Material.GRAY_STAINED_GLASS_PANE, " ", List.of());
        for (int slot = 0; slot < guiSize; slot++) inventory.setItem(slot, filler.clone());

        int start = safePage * kitsPerPage;
        int end = Math.min(start + kitsPerPage, names.size());
        Map<Integer, String> occupied = new LinkedHashMap<>();

        for (int index = start; index < end; index++) {
            String name = names.get(index);
            String path = "kits." + name;
            String permission = kits.getString(path + ".permission", getKitPermission(name));
            boolean unlocked = player.hasPermission(permission);

            Material icon = Material.matchMaterial(kits.getString(path + ".icon", "CHEST"));
            if (icon == null || !icon.isItem()) icon = Material.CHEST;
            if (!unlocked) icon = Material.BARRIER;

            long cooldownSeconds = Math.max(0L, kits.getLong(path + ".cooldown-seconds", 0L));
            long availableAt = cooldowns.getLong(player.getUniqueId() + "." + name, 0L);
            long remaining = player.hasPermission("berrykits.bypasscooldown") ? 0L
                    : Math.max(0L, (availableAt - System.currentTimeMillis() + 999L) / 1000L);
            String displayName = kits.getString(path + ".display-name", "&a" + name);

            List<String> lore = new ArrayList<>();
            lore.add("&7Kit: &f" + name);
            lore.add("&7Cooldown: &f" + formatDuration(cooldownSeconds));

            if (!unlocked) {
                lore.add("&cBrak uprawnienia: " + permission);
            } else if (remaining > 0L) {
                lore.add("&cDostępny za: &f" + formatDuration(remaining));
            } else {
                lore.add("&aGotowy do odebrania!");
                lore.add("");
                lore.add("&eKliknij, aby odebrać kit.");
            }

            int desiredSlot = kits.getInt(path + ".slot", index - start);
            if (desiredSlot < 0 || desiredSlot >= kitsPerPage || occupied.containsKey(desiredSlot)) {
                desiredSlot = findFreeKitSlot(occupied, kitsPerPage);
            }
            if (desiredSlot < 0) continue;

            occupied.put(desiredSlot, name);
            holder.addKit(desiredSlot, name);
            inventory.setItem(desiredSlot, menuItem(icon, displayName, lore));
        }

        int previousSlot = guiSize - 9;
        int pageSlot = guiSize - 5;
        int closeSlot = guiSize - 4;
        int nextSlot = guiSize - 1;

        if (safePage > 0) {
            inventory.setItem(previousSlot,
                    menuItem(Material.ARROW, "&ePoprzednia strona", List.of("&7Kliknij, aby wrócić.")));
        }
        inventory.setItem(pageSlot, menuItem(Material.PAPER,
                "&bStrona " + (safePage + 1) + "/" + (maxPage + 1),
                List.of("&7Liczba kitów: &f" + names.size(), "&7Rozmiar GUI: &f" + guiSize)));
        inventory.setItem(closeSlot,
                menuItem(Material.BARRIER, "&cZamknij", List.of("&7Kliknij, aby zamknąć menu.")));
        if (safePage < maxPage) {
            inventory.setItem(nextSlot,
                    menuItem(Material.ARROW, "&eNastępna strona", List.of("&7Kliknij, aby przejść dalej.")));
        }

        player.openInventory(inventory);
    }

    @EventHandler
    public void onKitMenuClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof KitMenuHolder holder)) return;

        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getClickedInventory() != event.getView().getTopInventory()) return;

        int slot = event.getRawSlot();
        int previousSlot = holder.guiSize() - 9;
        int closeSlot = holder.guiSize() - 4;
        int nextSlot = holder.guiSize() - 1;

        if (slot == closeSlot) {
            player.closeInventory();
            return;
        }
        if (slot == previousSlot) {
            openKitGui(player, holder.page() - 1);
            return;
        }
        if (slot == nextSlot) {
            openKitGui(player, holder.page() + 1);
            return;
        }

        String selectedKit = holder.kitAt(slot);
        if (selectedKit == null) return;

        player.closeInventory();
        claimKit(player, selectedKit);
    }

    @EventHandler
    public void onKitMenuDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof KitMenuHolder) {
            event.setCancelled(true);
        }
    }

    private List<String> getKitNames() {
        ConfigurationSection section = kits.getConfigurationSection("kits");
        if (section == null) return new ArrayList<>();
        return section.getKeys(false).stream()
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .collect(Collectors.toList());
    }

    private void saveKits() {
        try {
            kits.save(kitsFile);
        } catch (IOException exception) {
            getLogger().severe("Nie można zapisać kits.yml: " + exception.getMessage());
        }
    }

    private void saveCooldowns() {
        try {
            cooldowns.save(cooldownsFile);
        } catch (IOException exception) {
            getLogger().severe("Nie można zapisać cooldowns.yml: " + exception.getMessage());
        }
    }

    private String getKitPermission(String name) {
        // Plus is allowed in kit names, but the default Bukkit permission node uses "plus".
        return "berrykits.kit." + name.toLowerCase(Locale.ROOT).replace("+", "plus");
    }

    private String normalizeKitName(String name) {
        return name.toLowerCase(Locale.ROOT);
    }

    private boolean isValidKitName(String name) {
        return name.matches("[a-z0-9_+\\-]+");
    }

    private Long parseDuration(String input) {
        Matcher matcher = DURATION_PATTERN.matcher(input.toLowerCase(Locale.ROOT));
        if (!matcher.matches()) return null;

        try {
            long amount = Long.parseLong(matcher.group(1));
            String unit = matcher.group(2).toLowerCase(Locale.ROOT);
            long seconds = switch (unit) {
                case "s", "" -> amount;
                case "m" -> Math.multiplyExact(amount, 60L);
                case "h" -> Math.multiplyExact(amount, 3600L);
                case "d" -> Math.multiplyExact(amount, 86400L);
                default -> -1L;
            };
            long maxSafeSeconds = (Long.MAX_VALUE - System.currentTimeMillis()) / 1000L;
            return seconds < 0L || seconds > maxSafeSeconds ? null : seconds;
        } catch (ArithmeticException | NumberFormatException exception) {
            return null;
        }
    }

    private String formatDuration(long seconds) {
        if (seconds <= 0L) return "brak";
        long days = seconds / 86400L;
        long hours = (seconds % 86400L) / 3600L;
        long minutes = (seconds % 3600L) / 60L;
        long secs = seconds % 60L;
        List<String> parts = new ArrayList<>();
        if (days > 0L) parts.add(days + "d");
        if (hours > 0L) parts.add(hours + "h");
        if (minutes > 0L) parts.add(minutes + "m");
        if (secs > 0L && days == 0L) parts.add(secs + "s");
        return String.join(" ", parts);
    }

    private ItemStack menuItem(Material material, String displayName, List<String> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(color(displayName));
            meta.setLore(lore.stream().map(this::color).toList());
            item.setItemMeta(meta);
        }
        return item;
    }

    private boolean hasPermission(CommandSender sender, String permission) {
        if (sender.hasPermission(permission)) return true;
        send(sender, "no-permission");
        return false;
    }

    private boolean usage(CommandSender sender) {
        send(sender, "usage");
        return true;
    }

    private void send(CommandSender sender, String key) {
        String prefix = color(getConfig().getString("messages.prefix", ""));
        String message = color(getConfig().getString("messages." + key, "&cBrak wiadomości: " + key));
        sender.sendMessage(prefix + message);
    }

    private void send(CommandSender sender, String key, String... replacements) {
        String prefix = color(getConfig().getString("messages.prefix", ""));
        String message = getConfig().getString("messages." + key, "&cBrak wiadomości: " + key);
        for (int i = 0; i + 1 < replacements.length; i += 2) {
            message = message.replace(replacements[i], replacements[i + 1]);
        }
        sender.sendMessage(prefix + color(message));
    }

    private String color(String message) {
        return ChatColor.translateAlternateColorCodes('&', message == null ? "" : message);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> values = new ArrayList<>(getKitNames());
            if (sender.hasPermission("berrykits.admin")) {
                values.addAll(List.of("create", "delete", "setcooldown", "permission", "icon",
                        "setslot", "setsize", "give", "reload"));
            }
            String prefix = args[0].toLowerCase(Locale.ROOT);
            return values.stream()
                    .filter(value -> value.toLowerCase(Locale.ROOT).startsWith(prefix))
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .toList();
        }

        if (!sender.hasPermission("berrykits.admin")) return List.of();

        if (args.length == 2 &&
                List.of("delete", "setcooldown", "permission", "icon", "setslot").contains(args[0].toLowerCase(Locale.ROOT))) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            return getKitNames().stream().filter(name -> name.startsWith(prefix)).toList();
        }

        if (args.length == 2 && args[0].equalsIgnoreCase("give")) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            return Bukkit.getOnlinePlayers().stream()
                    .map(Player::getName)
                    .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(prefix))
                    .toList();
        }

        if (args.length == 3 && args[0].equalsIgnoreCase("give")) {
            String prefix = args[2].toLowerCase(Locale.ROOT);
            return getKitNames().stream().filter(name -> name.startsWith(prefix)).toList();
        }

        if (args.length == 2 && args[0].equalsIgnoreCase("setsize")) {
            String prefix = args[1];
            return ALLOWED_GUI_SIZES.stream().map(String::valueOf)
                    .filter(value -> value.startsWith(prefix)).toList();
        }

        if (args.length == 3 && args[0].equalsIgnoreCase("icon")) {
            String prefix = args[2].toUpperCase(Locale.ROOT);
            return Arrays.stream(Material.values())
                    .filter(Material::isItem)
                    .map(Enum::name)
                    .filter(name -> name.startsWith(prefix))
                    .limit(50)
                    .toList();
        }

        if (args.length == 3 && args[0].equalsIgnoreCase("setslot")) {
            String prefix = args[2];
            int kitsPerPage = getGuiSize() - 9;
            List<String> values = new ArrayList<>();
            for (int slot = 0; slot < kitsPerPage; slot++) values.add(String.valueOf(slot));
            return values.stream().filter(value -> value.startsWith(prefix)).toList();
        }

        return List.of();
    }

    private static final class KitMenuHolder implements InventoryHolder {
        private final int page;
        private final int guiSize;
        private final Map<Integer, String> kitSlots = new HashMap<>();
        private Inventory inventory;

        private KitMenuHolder(int page, int guiSize) {
            this.page = page;
            this.guiSize = guiSize;
        }

        private int page() {
            return page;
        }

        private int guiSize() {
            return guiSize;
        }

        private void addKit(int slot, String name) {
            kitSlots.put(slot, name);
        }

        private String kitAt(int slot) {
            return kitSlots.get(slot);
        }

        private void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }
}
