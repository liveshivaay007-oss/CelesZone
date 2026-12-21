package fun.celestix.celeszone;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;

public class CelesZonePlugin extends JavaPlugin implements CommandExecutor, Listener {

    private final Map<UUID, Location> pos1Map = new HashMap<>();
    private final Map<UUID, Location> pos2Map = new HashMap<>();
    private final Map<UUID, Long> cooldownMap = new HashMap<>();
    private final Map<String, Zone> zones = new HashMap<>();

    private static final String WAND_NAME = ChatColor.GOLD + "CelesZone Wand";

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadZones();
        Objects.requireNonNull(getCommand("celeszone")).setExecutor(this);
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("CelesZone enabled! Loaded " + zones.size() + " zones.");
    }

    @Override
    public void onDisable() {
        saveZones();
    }

    private void loadZones() {
        zones.clear();
        ConfigurationSection sec = getConfig().getConfigurationSection("zones");
        if (sec == null) return;
        for (String name : sec.getKeys(false)) {
            ConfigurationSection z = sec.getConfigurationSection(name);
            if (z == null) continue;
            String world = z.getString("world");
            int minX = z.getInt("minX"), minY = z.getInt("minY"), minZ = z.getInt("minZ");
            int maxX = z.getInt("maxX"), maxY = z.getInt("maxY"), maxZ = z.getInt("maxZ");
            String playerCmd = z.getString("player_command", "");
            String consoleCmd = z.getString("console_command", "");
            zones.put(name.toLowerCase(), new Zone(name, world, minX, minY, minZ, maxX, maxY, maxZ, playerCmd, consoleCmd));
        }
    }

    private void saveZones() {
        getConfig().set("zones", null);
        for (Zone z : zones.values()) {
            String path = "zones." + z.name.toLowerCase();
            getConfig().set(path + ".world", z.world);
            getConfig().set(path + ".minX", z.minX);
            getConfig().set(path + ".minY", z.minY);
            getConfig().set(path + ".minZ", z.minZ);
            getConfig().set(path + ".maxX", z.maxX);
            getConfig().set(path + ".maxY", z.maxY);
            getConfig().set(path + ".maxZ", z.maxZ);
            getConfig().set(path + ".player_command", z.playerCommand);
            getConfig().set(path + ".console_command", z.consoleCommand);
        }
        saveConfig();
    }

    private ItemStack createWand() {
        ItemStack item = new ItemStack(Material.GOLDEN_AXE);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(WAND_NAME);
            meta.setLore(Arrays.asList(
                    ChatColor.GRAY + "Left-Click: Set Pos 1",
                    ChatColor.GRAY + "Right-Click: Set Pos 2"
            ));
            item.setItemMeta(meta);
        }
        return item;
    }

    private boolean isWand(ItemStack item) {
        if (item == null || item.getType() != Material.GOLDEN_AXE || !item.hasItemMeta()) return false;
        ItemMeta meta = item.getItemMeta();
        return meta != null && WAND_NAME.equals(meta.getDisplayName());
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can use this command.");
            return true;
        }
        if (!player.hasPermission("celeszone.admin")) {
            player.sendMessage(ChatColor.RED + "You don't have permission.");
            return true;
        }

        if (args.length == 0) {
            player.sendMessage(ChatColor.YELLOW + "Usage:");
            player.sendMessage(ChatColor.GRAY + "/celeszone wand");
            player.sendMessage(ChatColor.GRAY + "/celeszone create <name>");
            player.sendMessage(ChatColor.GRAY + "/celeszone edit <name> <player_command|console_command> <cmd>");
            player.sendMessage(ChatColor.GRAY + "/celeszone delete <name>");
            player.sendMessage(ChatColor.GRAY + "/celeszone list");
            return true;
        }

        String sub = args[0].toLowerCase();

        switch (sub) {
            case "wand":
                player.getInventory().addItem(createWand());
                player.sendMessage(ChatColor.GREEN + "CelesZone Wand mil gaya! Left-click = Pos 1, Right-click = Pos 2.");
                break;

            case "create":
                if (args.length < 2) {
                    player.sendMessage(ChatColor.RED + "Usage: /celeszone create <name>");
                    return true;
                }
                Location p1 = pos1Map.get(player.getUniqueId());
                Location p2 = pos2Map.get(player.getUniqueId());
                if (p1 == null || p2 == null || !Objects.equals(p1.getWorld(), p2.getWorld())) {
                    player.sendMessage(ChatColor.RED + "Pehle wand se Pos 1 aur Pos 2 same world mein select karo!");
                    return true;
                }
                String name = args[1].toLowerCase();
                Zone zone = new Zone(
                        name,
                        p1.getWorld().getName(),
                        Math.min(p1.getBlockX(), p2.getBlockX()),
                        Math.min(p1.getBlockY(), p2.getBlockY()),
                        Math.min(p1.getBlockZ(), p2.getBlockZ()),
                        Math.max(p1.getBlockX(), p2.getBlockX()),
                        Math.max(p1.getBlockY(), p2.getBlockY()),
                        Math.max(p1.getBlockZ(), p2.getBlockZ()),
                        "",
                        ""
                );
                zones.put(name, zone);
                saveZones();
                player.sendMessage(ChatColor.GREEN + "Zone '" + name + "' create ho gaya!");
                player.sendMessage(ChatColor.YELLOW + "Ab command set karo: /celeszone edit " + name + " player_command rtp");
                break;

            case "edit":
                if (args.length < 4) {
                    player.sendMessage(ChatColor.RED + "Usage: /celeszone edit <name> <player_command|console_command> <command>");
                    return true;
                }
                Zone target = zones.get(args[1].toLowerCase());
                if (target == null) {
                    player.sendMessage(ChatColor.RED + "Zone '" + args[1] + "' nahi mila!");
                    return true;
                }
                String type = args[2].toLowerCase();
                String cmd = String.join(" ", Arrays.copyOfRange(args, 3, args.length));
                if (cmd.startsWith("/")) cmd = cmd.substring(1);

                if (type.equals("player_command")) {
                    target.playerCommand = cmd;
                    saveZones();
                    player.sendMessage(ChatColor.GREEN + "Zone '" + target.name + "' player_command set: /" + cmd);
                } else if (type.equals("console_command")) {
                    target.consoleCommand = cmd;
                    saveZones();
                    player.sendMessage(ChatColor.GREEN + "Zone '" + target.name + "' console_command set: " + cmd);
                } else {
                    player.sendMessage(ChatColor.RED + "Type sirf 'player_command' ya 'console_command' ho sakta hai.");
                }
                break;

            case "delete":
                if (args.length < 2) {
                    player.sendMessage(ChatColor.RED + "Usage: /celeszone delete <name>");
                    return true;
                }
                if (zones.remove(args[1].toLowerCase()) != null) {
                    saveZones();
                    player.sendMessage(ChatColor.GREEN + "Zone '" + args[1] + "' delete ho gaya.");
                } else {
                    player.sendMessage(ChatColor.RED + "Zone nahi mila.");
                }
                break;

            case "list":
                if (zones.isEmpty()) {
                    player.sendMessage(ChatColor.YELLOW + "Abhi koi zone nahi bana hai.");
                } else {
                    player.sendMessage(ChatColor.GREEN + "Zones: " + String.join(", ", zones.keySet()));
                }
                break;

            default:
                player.sendMessage(ChatColor.RED + "Unknown subcommand. /celeszone likh kar dekho.");
        }
        return true;
    }

    @EventHandler
    public void onWandInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        Player player = e.getPlayer();
        if (!isWand(player.getInventory().getItemInMainHand())) return;
        if (!player.hasPermission("celeszone.admin")) return;
        if (e.getClickedBlock() == null) return;

        e.setCancelled(true);
        Location loc = e.getClickedBlock().getLocation();
        if (e.getAction() == Action.LEFT_CLICK_BLOCK) {
            pos1Map.put(player.getUniqueId(), loc);
            player.sendMessage(ChatColor.AQUA + "Pos 1 set: " + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ());
        } else if (e.getAction() == Action.RIGHT_CLICK_BLOCK) {
            pos2Map.put(player.getUniqueId(), loc);
            player.sendMessage(ChatColor.AQUA + "Pos 2 set: " + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ());
        }
    }

    @EventHandler
    public void onPlayerPortal(PlayerPortalEvent e) {
        Location loc = e.getFrom();
        for (Zone z : zones.values()) {
            if (z.isInside(loc)) {
                e.setCancelled(true);
                triggerZone(e.getPlayer(), z);
                return;
            }
        }
    }

    @EventHandler
    public void onPlayerMove(PlayerMoveEvent e) {
        if (e.getTo() == null) return;
        if (e.getFrom().getBlockX() == e.getTo().getBlockX()
                && e.getFrom().getBlockY() == e.getTo().getBlockY()
                && e.getFrom().getBlockZ() == e.getTo().getBlockZ()) {
            return;
        }
        Player player = e.getPlayer();
        for (Zone z : zones.values()) {
            if (z.isInside(e.getTo()) && !z.isInside(e.getFrom())) {
                triggerZone(player, z);
                return;
            }
        }
    }

    private void triggerZone(Player player, Zone zone) {
        long now = System.currentTimeMillis();
        long last = cooldownMap.getOrDefault(player.getUniqueId(), 0L);
        if (now - last < 5000) return;
        cooldownMap.put(player.getUniqueId(), now);

        if (zone.playerCommand != null && !zone.playerCommand.isEmpty()) {
            String cmd = zone.playerCommand.replace("%player%", player.getName());
            player.performCommand(cmd);
        }
        if (zone.consoleCommand != null && !zone.consoleCommand.isEmpty()) {
            String cmd = zone.consoleCommand.replace("%player%", player.getName());
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
        }
    }

    private static class Zone {
        final String name;
        final String world;
        final int minX, minY, minZ, maxX, maxY, maxZ;
        String playerCommand;
        String consoleCommand;

        Zone(String name, String world, int minX, int minY, int minZ, int maxX, int maxY, int maxZ,
             String playerCommand, String consoleCommand) {
            this.name = name;
            this.world = world;
            this.minX = minX;
            this.minY = minY;
            this.minZ = minZ;
            this.maxX = maxX;
            this.maxY = maxY;
            this.maxZ = maxZ;
            this.playerCommand = playerCommand;
            this.consoleCommand = consoleCommand;
        }

        boolean isInside(Location loc) {
            if (loc.getWorld() == null || !loc.getWorld().getName().equals(world)) return false;
            int x = loc.getBlockX(), y = loc.getBlockY(), z = loc.getBlockZ();
            return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
        }
    }
}