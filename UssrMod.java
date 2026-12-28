package ussr;

import com.google.gson.Gson;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public class UssrMod implements ModInitializer {
    static final Map<String, String> LEADERS = new LinkedHashMap<>();
    static {
        LEADERS.put("lenin", "Ленин");
        LEADERS.put("stalin", "Сталин");
        LEADERS.put("malenkov", "Маленков");
        LEADERS.put("khrushchev", "Хрущёв");
        LEADERS.put("brezhnev", "Брежнев");
        LEADERS.put("andropov", "Андропов");
        LEADERS.put("chernenko", "Черненко");
        LEADERS.put("gorbachev", "Горбачёв");
    }

    private Data data = new Data();
    private MinecraftServer server;
    private int ticks;
    private final Map<UUID, Long> salary = new HashMap<>();

    private Path file() { return server.getWorldPath(LevelResource.ROOT).resolve("ussr.json"); }

    private void load() {
        data = new Data();
        try {
            if (Files.exists(file())) data = new Gson().fromJson(Files.readString(file()), Data.class);
        } catch (IOException e) { throw new RuntimeException(e); }
    }

    private void save() {
        try { Files.writeString(file(), new Gson().toJson(data)); }
        catch (IOException e) { e.printStackTrace(); }
    }

    private City city() { return new City(server, data); }

    private static void tell(ServerPlayer p, String s) { p.sendSystemMessage(Component.literal(s)); }

    private void all(String s) { server.getPlayerList().broadcastSystemMessage(Component.literal(s), false); }

    private boolean isDictator(ServerPlayer p) { return p.getUUID().toString().equals(data.dictator); }

    private static String name(ServerPlayer p) { return p.getScoreboardName(); }

    private void tp(ServerPlayer p, int x, int y, int z) {
        city().run("execute in minecraft:overworld run tp " + name(p) + " " + city().at(x, y, z));
    }

    private boolean inside(BlockPos pos, int x1, int z1, int x2, int z2) {
        int x = pos.getX() - data.ox, z = pos.getZ() - data.oz;
        return x >= x1 && x <= x2 && z >= z1 && z <= z2;
    }

    // ---------- рубли ----------
    private void giveMoney(ServerPlayer p, int amount) {
        for (int v : new int[]{100, 10, 1}) {
            int n = amount / v;
            amount %= v;
            while (n > 0) {
                int k = Math.min(n, 64);
                city().run("give " + name(p) + " paper[custom_name=\"" + v + " руб. СССР\",custom_data={sovruble:" + v + "}] " + k);
                n -= k;
            }
        }
    }

    private static int value(ItemStack s) {
        CustomData c = s.get(DataComponents.CUSTOM_DATA);
        return c == null ? 0 : c.copyTag().getIntOr("sovruble", 0);
    }

    private int balance(ServerPlayer p) {
        int sum = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            sum += value(s) * s.getCount();
        }
        return sum;
    }

    private boolean takeMoney(ServerPlayer p, int amount) {
        int total = balance(p);
        if (total < amount) return false;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (value(s) > 0) s.setCount(0);
        }
        giveMoney(p, total - amount);
        return true;
    }

    // ---------- власть ----------
    private void crown(ServerPlayer p) {
        data.dictator = p.getUUID().toString();
        data.dictatorName = name(p);
        data.leader = "Вождь";
        if (!data.built) {
            data.ox = p.getBlockX();
            data.oz = p.getBlockZ();
            data.oy = server.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, data.ox, data.oz);
            city().build();
            data.built = true;
        }
        tp(p, 0, 0, -30);
        team(p);
        save();
        all("☭ " + name(p) + " теперь диктатор!");
        tell(p, "Выбери образ (нажми на имя):");
        LEADERS.forEach((id, title) -> p.sendSystemMessage(Component.literal("  [" + title + "]")
                .withStyle(s -> s.withClickEvent(new ClickEvent.RunCommand("/leader " + id)))));
    }

    private void team(ServerPlayer p) {
        City c = city();
        c.run("team add ussr_boss");
        c.run("team empty ussr_boss");
        c.run("team modify ussr_boss color red");
        c.run("team modify ussr_boss prefix \"[" + data.leader + "] \"");
        c.run("team join ussr_boss " + name(p));
    }

    // ---------- тюрьмы ----------
    private void arrest(ServerPlayer p, boolean gulag, int minutes) {
        String key = p.getUUID().toString();
        Data.Prisoner old = data.prisoners.get(key);
        Data.Prisoner pr = new Data.Prisoner();
        pr.gulag = gulag;
        pr.until = System.currentTimeMillis() + minutes * 60_000L;
        pr.mode = old != null ? old.mode : p.gameMode.getGameModeForPlayer().getName();
        data.prisoners.put(key, pr);
        sendToCell(p, pr);
        save();
        all(name(p) + " отправлен " + (gulag ? "в ГУЛАГ" : "в тюрьму") + " на " + minutes + " мин.");
    }

    private void sendToCell(ServerPlayer p, Data.Prisoner pr) {
        city().run("gamemode adventure " + name(p));
        if (pr.gulag) tp(p, -33, 0, -16); else tp(p, -36, 0, 22);
    }

    private void release(ServerPlayer p) {
        Data.Prisoner pr = data.prisoners.remove(p.getUUID().toString());
        if (pr == null) return;
        city().run("gamemode " + pr.mode + " " + name(p));
        tp(p, 0, 0, 0);
        save();
        all(name(p) + " вышел на свободу.");
    }

    private void tick() {
        if (++ticks % 20 != 0) return;
        for (ServerPlayer p : new ArrayList<>(server.getPlayerList().getPlayers())) {
            Data.Prisoner pr = data.prisoners.get(p.getUUID().toString());
            if (pr == null || !p.isAlive()) continue;
            if (System.currentTimeMillis() >= pr.until) { release(p); continue; }
            boolean ok = p.level() == server.overworld() && (pr.gulag
                    ? inside(p.blockPosition(), -42, -26, -24, -6)
                    : inside(p.blockPosition(), -42, 16, -30, 28));
            if (!ok) sendToCell(p, pr);
        }
    }

    // ---------- защита построек ----------
    private boolean canBreak(ServerPlayer p, BlockPos pos) {
        if (!data.built || p.level() != server.overworld() || pos.getY() < data.oy - 3) return true;
        for (int i = 0; i < City.HOUSES.length; i++) {
            int x = City.HOUSES[i][0], z = City.HOUSES[i][1];
            if (inside(pos, x, z, x + 7, z + 7))
                return p.getUUID().toString().equals(data.houses.get(i));
        }
        return isDictator(p) || !inside(pos, -45, -45, 45, 45);
    }

    // ---------- команды ----------
    private interface Action { void run(ServerPlayer p, CommandContext<CommandSourceStack> c) throws CommandSyntaxException; }

    private static int player(CommandContext<CommandSourceStack> c, Action a) throws CommandSyntaxException {
        a.run(c.getSource().getPlayerOrException(), c);
        return 1;
    }

    private int boss(CommandContext<CommandSourceStack> c, Action a) throws CommandSyntaxException {
        return player(c, (p, x) -> {
            if (isDictator(p)) a.run(p, x);
            else tell(p, "Это может только диктатор.");
        });
    }

    @Override
    public void onInitialize() {
        ServerLifecycleEvents.SERVER_STARTED.register(s -> { server = s; load(); });
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> save());
        ServerTickEvents.END_SERVER_TICK.register(s -> tick());

        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, be) ->
                !(player instanceof ServerPlayer p) || canBreak(p, pos));

        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (!(entity instanceof ServerPlayer p) || !data.built) return;
            if (isDictator(p)) {
                city().mausoleum(name(p), data.leader);
                city().run("team leave " + name(p));
                data.dictator = null;
                data.dictatorName = null;
                all("Диктатор умер. Он покоится в мавзолее. Власть свободна!");
            } else {
                city().grave(name(p));
                all(name(p) + " похоронен на кладбище.");
            }
            save();
        });

        ServerPlayerEvents.AFTER_RESPAWN.register((oldP, newP, alive) -> {
            Data.Prisoner pr = data.prisoners.get(newP.getUUID().toString());
            if (pr != null) sendToCell(newP, pr);
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, access, env) -> {
            dispatcher.register(Commands.literal("dictator")
                .then(Commands.argument("nick", EntityArgument.player()).executes(c -> player(c, (p, x) -> {
                    ServerPlayer target = EntityArgument.getPlayer(x, "nick");
                    if (data.dictator != null && !isDictator(p)) tell(p, "Власть занята: " + data.dictatorName);
                    else if (data.prisoners.containsKey(target.getUUID().toString())) tell(p, "Заключённый не может править.");
                    else if (!data.built && target.level() != server.overworld()) tell(p, "Город строится только в обычном мире.");
                    else crown(target);
                }))));

            dispatcher.register(Commands.literal("dictatorreset")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .executes(c -> {
                    data.dictator = null;
                    data.dictatorName = null;
                    city().run("team empty ussr_boss");
                    save();
                    all("Диктатор свергнут.");
                    return 1;
                }));

            var leader = Commands.literal("leader");
            LEADERS.forEach((id, title) -> leader.then(Commands.literal(id).executes(c -> boss(c, (p, x) -> {
                data.leader = title;
                team(p);
                save();
                all("☭ " + name(p) + " правит как " + title + ".");
            }))));
            dispatcher.register(leader);

            dispatcher.register(Commands.literal("law")
                .then(Commands.literal("list").executes(c -> player(c, (p, x) -> {
                    if (data.laws.isEmpty()) tell(p, "Законов пока нет.");
                    for (int i = 0; i < data.laws.size(); i++) tell(p, (i + 1) + ". " + data.laws.get(i));
                })))
                .then(Commands.literal("add").then(Commands.argument("text", StringArgumentType.greedyString())
                    .executes(c -> boss(c, (p, x) -> {
                        data.laws.add(StringArgumentType.getString(x, "text"));
                        save();
                        all("Новый закон: " + data.laws.get(data.laws.size() - 1));
                    }))))
                .then(Commands.literal("remove").then(Commands.argument("n", IntegerArgumentType.integer(1))
                    .executes(c -> boss(c, (p, x) -> {
                        int n = IntegerArgumentType.getInteger(x, "n");
                        if (n > data.laws.size()) { tell(p, "Нет такого закона."); return; }
                        all("Закон отменён: " + data.laws.remove(n - 1));
                        save();
                    })))));

            for (String cmd : new String[]{"gulag", "jail"}) {
                dispatcher.register(Commands.literal(cmd).then(Commands.argument("nick", EntityArgument.player())
                    .then(Commands.argument("minutes", IntegerArgumentType.integer(1, 60)).executes(c -> boss(c, (p, x) -> {
                        ServerPlayer t = EntityArgument.getPlayer(x, "nick");
                        if (t == p) tell(p, "Себя посадить нельзя.");
                        else arrest(t, cmd.equals("gulag"), IntegerArgumentType.getInteger(x, "minutes"));
                    })))));
            }

            dispatcher.register(Commands.literal("amnesty").then(Commands.argument("nick", EntityArgument.player())
                .executes(c -> boss(c, (p, x) -> release(EntityArgument.getPlayer(x, "nick"))))));

            dispatcher.register(Commands.literal("rubles")
                .executes(c -> player(c, (p, x) -> tell(p, "У тебя " + balance(p) + " руб."))));

            dispatcher.register(Commands.literal("salary").executes(c -> player(c, (p, x) -> {
                long now = System.currentTimeMillis();
                if (now - salary.getOrDefault(p.getUUID(), 0L) < 600_000L) { tell(p, "Зарплата раз в 10 минут."); return; }
                salary.put(p.getUUID(), now);
                giveMoney(p, 50);
                tell(p, "Получено 50 рублей.");
            })));

            dispatcher.register(Commands.literal("printmoney").then(Commands.argument("nick", EntityArgument.player())
                .then(Commands.argument("amount", IntegerArgumentType.integer(1, 10000)).executes(c -> boss(c, (p, x) ->
                    giveMoney(EntityArgument.getPlayer(x, "nick"), IntegerArgumentType.getInteger(x, "amount")))))));

            dispatcher.register(Commands.literal("house").then(Commands.literal("buy")
                .then(Commands.argument("n", IntegerArgumentType.integer(1, City.HOUSES.length)).executes(c -> player(c, (p, x) -> {
                    int i = IntegerArgumentType.getInteger(x, "n") - 1;
                    if (!data.built) tell(p, "Город ещё не построен.");
                    else if (data.houses.containsKey(i)) tell(p, "Дом уже куплен.");
                    else if (!takeMoney(p, 100)) tell(p, "Нужно 100 рублей.");
                    else {
                        data.houses.put(i, p.getUUID().toString());
                        save();
                        tell(p, "Дом " + (i + 1) + " твой!");
                    }
                })))));
        });
    }
}
