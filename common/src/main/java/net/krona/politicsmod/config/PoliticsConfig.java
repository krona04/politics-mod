package net.krona.politicsmod.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import net.krona.politicsmod.Politicsmod;
import net.krona.politicsmod.platform.PlatformHelper;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Server balance config: config/politicsmod.json.
 *
 * Created on first launch with default values. Keys missing from the file
 * (for example after a mod update) fall back to defaults and are written back.
 * Reload without a restart: /politicsmod reload.
 */
public final class PoliticsConfig {

    private static final String FILE_NAME = Politicsmod.MODID + ".json";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static PoliticsConfig instance = new PoliticsConfig();

    /** Version of the default values; older files get the new balance where they still had the old defaults. */
    private static final int CURRENT_VERSION = 3;
    public int configVersion = CURRENT_VERSION;

    // ── Territory ────────────────────────────────────────────────────────
    @ConfigSection("territory")
    @ConfigDoc("Treasury of a newly founded country, $.")
    public int startingTreasury = 2_500;
    @ConfigDoc("Price of a country chunk while the country is small, $.")
    public int countryChunkPrice = 300;
    @ConfigDoc("Each chunk the country owns above chunkPriceGrowthStart makes the next one this much dearer, %.")
    public int chunkPriceGrowthPercent = 2;
    @ConfigDoc("Size (chunks) up to which the chunk price stays at countryChunkPrice. A new country owns 25.")
    public int chunkPriceGrowthStart = 25;
    @ConfigDoc("Upper limit of a country chunk price, $.")
    public int maxChunkPrice = 5_000;
    @ConfigDoc("A chunk that does not touch the country's land (an outpost) costs this many times more.")
    public int outpostPriceMultiplier = 3;
    @ConfigDoc("Price of adding a chunk to a city, $.")
    public int cityChunkPrice = 100;
    @ConfigDoc("Upkeep per chunk per economy cycle, $.")
    public int upkeepPerChunk = 2;
    @ConfigDoc("Chunks every country keeps without upkeep (the capital's core).")
    public int upkeepFreeChunks = 9;

    // ── Economy ──────────────────────────────────────────────────────────
    @ConfigSection("economy")
    @ConfigDoc("Economy cycle length in ticks (20 ticks = 1 second): 3 minutes.")
    public int economyCycleTicks = 3_600;
    @ConfigDoc("At dawn every country gets one chat report with the totals of the past day's cycles.")
    public boolean economyDailyReport = true;
    @ConfigDoc("Income per tax block per cycle, $.")
    public int incomePerTaxBlock = 16;
    @ConfigDoc("Maximum tax blocks per chunk.")
    public int maxTaxBlocksPerChunk = 2;
    @ConfigDoc("Treasury limit without vaults, $.")
    public int baseMaxBalance = 10_000;
    @ConfigDoc("Treasury limit bonus per vault, $.")
    public int vaultBalanceBonus = 10_000;
    @ConfigDoc("Income per active embassy per cycle, $.")
    public int embassyIncomeBonus = 40;

    // ── Diplomacy ────────────────────────────────────────────────────────
    @ConfigSection("diplomacy")
    @ConfigDoc("Cost of declaring war, $.")
    public int warCost = 500;
    @ConfigDoc("Cooldown between war declarations, minutes.")
    public int warCooldownMinutes = 10;
    @ConfigDoc("Tribute after surrender, % of income.")
    public int tributeRateDefault = 20;
    @ConfigDoc("Federal tax (%) at which mayors may secede.")
    public int secedeThresholdPercent = 80;

    // ── Market (trade warehouse) ─────────────────────────────────────────
    @ConfigSection("market")
    @ConfigDoc("Market fee taken from the seller, %. Allies trade without a fee.")
    public int marketFeePercent = 5;
    @ConfigDoc("Maximum active listings per country.")
    public int maxListingsPerCountry = 27;
    @ConfigDoc("Maximum active personal listings per player.")
    public int maxListingsPerPlayer = 9;
    @ConfigDoc("Maximum listing price, $.")
    public int maxListingPrice = 1_000_000;

    // ── Personal wallets ─────────────────────────────────────────────────
    @ConfigSection("wallets")
    @ConfigDoc("Money a player starts with the first time a wallet is created, $.")
    public int walletStartBalance = 100;
    @ConfigDoc("Upper limit of a single wallet, $.")
    public int walletMaxBalance = 10_000_000;
    @ConfigDoc("How many operations each wallet keeps in its history.")
    public int walletHistorySize = 50;
    @ConfigDoc("Maximum salary the leader can assign to one citizen per cycle, $.")
    public int maxSalary = 10_000;
    @ConfigDoc("Income tax a new country starts with, %.")
    public int defaultIncomeTaxPercent = 10;
    @ConfigDoc("Highest income tax a leader can set, %.")
    public int maxIncomeTaxPercent = 50;

    // ── Currency exchange ────────────────────────────────────────────────
    @ConfigSection("economy")
    @ConfigDoc("Players can turn an item into wallet money (command or right-click on a vault).")
    public boolean exchangeEnabled = true;
    @ConfigDoc("Item accepted by the exchange.")
    public String exchangeItem = "minecraft:emerald";
    @ConfigDoc("Money per item, $.")
    public int exchangeRate = 10;
    @ConfigDoc("Allow turning money back into items. Off by default: tax income would otherwise mint items.")
    public boolean exchangeWithdrawEnabled = false;

    // ── Protection ───────────────────────────────────────────────────────
    @ConfigSection("protection")
    @ConfigDoc("Creative players ignore territory protection (0.3 behaviour). Operators always do.")
    public boolean creativeBypassesProtection = false;
    @ConfigDoc("Default for the PvP flag: players may fight each other on a country's land. Countries and cities can change it.")
    public boolean flagDefaultPvp = true;
    @ConfigDoc("Default for the explosions flag: TNT and other blocks may blow up on a country's land. Countries and cities can change it.")
    public boolean flagDefaultExplosions = false;
    @ConfigDoc("Default for the mob explosions flag: creepers and other mobs may damage a country's land. Countries and cities can change it.")
    public boolean flagDefaultMobExplosions = false;
    @ConfigDoc("Default for the fire flag: fire may spread on a country's land. Countries and cities can change it.")
    public boolean flagDefaultFireSpread = false;
    @ConfigDoc("Default for the item pickup flag: strangers may pick up items on a country's land. Countries and cities can change it.")
    public boolean flagDefaultItemPickup = true;
    @ConfigDoc("Default for the entry flag: strangers may enter a country's land. Countries and cities can change it.")
    public boolean flagDefaultEntry = true;

    // ── Plots ────────────────────────────────────────────────────────────
    @ConfigSection("protection")
    @ConfigDoc("Maximum plots one player can own or rent across the server.")
    public int maxPlotsPerPlayer = 3;

    // ── Roles ────────────────────────────────────────────────────────────
    @ConfigSection("protection")
    @ConfigDoc("What each role may do besides building. The leader can always do everything. Actions: INVITE, KICK, CLAIM_CITY, MANAGE_EMBASSIES, SPEND_TREASURY, BUY_TERRITORY, MANAGE_PLOTS, SELL_FOR_STATE.")
    public java.util.Map<String, java.util.List<String>> rolePermissions = defaultRolePermissions();

    // ── Elections ────────────────────────────────────────────────────────
    @ConfigSection("politics")
    @ConfigDoc("How long an election lasts, minutes.")
    public int electionDurationMinutes = 10;
    @ConfigDoc("Minimum time between two elections in one country, minutes.")
    public int electionCooldownMinutes = 60;
    @ConfigDoc("Share of citizens (%) whose petition starts a leader election.")
    public int petitionPercent = 50;

    // ── Laws ─────────────────────────────────────────────────────────────
    @ConfigSection("politics")
    @ConfigDoc("Minimum time between two law changes in one country, minutes.")
    public int lawChangeCooldownMinutes = 30;
    @ConfigDoc("Martial law: tax income is lowered by this share, %.")
    public int martialLawIncomePenaltyPercent = 30;
    @ConfigDoc("Martial law: sieges against the country take this many times longer.")
    public int martialLawSiegeMultiplier = 2;
    @ConfigDoc("Free trade: embassy income is raised by this share, %.")
    public int freeTradeEmbassyBonusPercent = 50;

    // ── Sieges ───────────────────────────────────────────────────────────
    @ConfigSection("diplomacy")
    @ConfigDoc("Cost of starting a siege, $.")
    public int siegeCost = 250;
    @ConfigDoc("How long attackers must hold a chunk to capture it, seconds.")
    public int siegeHoldSeconds = 180;
    @ConfigDoc("A siege fails after this many seconds without attackers in the chunk.")
    public int siegeGraceSeconds = 60;
    @ConfigDoc("Sieges one country can run at the same time.")
    public int maxSiegesPerCountry = 1;

    // ── World Expo (0.5.3) ───────────────────────────────────────────────
    @ConfigSection("diplomacy")
    @ConfigDoc("The World Expo: every few hours countries show exhibits in their pavilions and players vote.")
    public boolean expoEnabled = true;
    @ConfigDoc("Economy cycles from the end of one expo to the opening of the next.")
    public int expoIntervalCycles = 160;
    @ConfigDoc("How long an expo stays open, economy cycles.")
    public int expoDurationCycles = 40;
    @ConfigDoc("Points one player's vote gives a country at the expo.")
    public int expoVotePoints = 5;
    @ConfigDoc("Prestige of the winner of an expo; the second gets half, the third a fifth.")
    public int expoWinnerPrestige = 10;

    // ── Debt and loans ───────────────────────────────────────────────────
    @ConfigSection("economy")
    @ConfigDoc("How far a treasury may go below zero, $. Upkeep and loan payments stop at this limit.")
    public int maxDebt = 50_000;
    @ConfigDoc("Highest interest a loan may have, %.")
    public int maxLoanInterestPercent = 50;
    @ConfigDoc("Longest repayment period of a loan, economy cycles.")
    public int maxLoanCycles = 140;

    // ── News ─────────────────────────────────────────────────────────────
    @ConfigSection("other")
    @ConfigDoc("How many news entries the server keeps.")
    public int newsMaxEntries = 100;

    // ── Maps ─────────────────────────────────────────────────────────────
    @ConfigSection("maps")
    @ConfigDoc("Show country borders on BlueMap and Dynmap when they are installed.")
    public boolean webMapsEnabled = true;
    @ConfigDoc("How often web map layers are refreshed after a change, seconds.")
    public int webMapUpdateSeconds = 30;

    // ── Settlement mods (NeoForge) ───────────────────────────────────────
    @ConfigSection("settlements")
    @ConfigDoc("MineColonies: colonies count as settlements of the country their owner belongs to.")
    public boolean minecoloniesEnabled = true;
    @ConfigDoc("Tax a colony of a citizen pays per colonist each cycle, $.")
    public int colonyTaxPerCitizen = 4;
    @ConfigDoc("Happy colonies pay more: ×0.5 at happiness 0, ×1 at 5, ×1.5 at 10.")
    public boolean colonyTaxFollowsHappiness = true;
    @ConfigDoc("Citizens and allies get the Friend rank in a citizen's colony, enemies at war the Hostile one (its guards attack them).")
    public boolean colonyRanksFollowDiplomacy = true;
    @ConfigDoc("Millénaire: villages a citizen controls count as settlements of their country.")
    public boolean millenaireEnabled = true;
    @ConfigDoc("Tax a Millénaire village a citizen controls pays per villager each cycle, $.")
    public int villageTaxPerVillager = 2;
    @ConfigDoc("Reputation a citizen needs in a village before the leader can annex it (8192 = friend of the village).")
    public int villageAnnexReputation = 8192;
    @ConfigDoc("An annexed village breaks away when no citizen keeps at least this reputation there (1024 = regular visitor).")
    public int villageKeepReputation = 1024;
    @ConfigDoc("Annexed villages pay this share of the full village tax, %.")
    public int annexedVillageTributePercent = 50;
    @ConfigDoc("Countries cannot claim the land of other players' colonies or of Millénaire villages they don't control.")
    public boolean settlementsBlockClaims = true;

    // ── Realm: stability, legitimacy, prestige, cores, development (0.5) ─
    @ConfigSection("realm")
    @ConfigDoc("The whole layer. Off: no stability, legitimacy, prestige, cores, development or unrest, the economy works as in 0.4.")
    public boolean realmEnabled = true;
    @ConfigDoc("Stability of a newly founded country, −3…+3.")
    public int startingStability = 1;
    @ConfigDoc("Tax income per stability level, %: +3 gives +15%, −3 gives −15%.")
    public int stabilityTaxPercent = 5;
    @ConfigDoc("Progress points that move stability one level. Peace, war, debt and the rest add or take points every cycle.")
    public int stabilityProgressPerLevel = 100;
    @ConfigDoc("Price of the leader's \"restore order\" action, $; multiplied by (stability + 4), so it is cheapest in a crisis.")
    public int stabilizeBaseCost = 1_000;
    @ConfigDoc("Stability progress that action gives.")
    public int stabilizeProgress = 50;
    @ConfigDoc("Minimum time between two \"restore order\" actions, minutes.")
    public int stabilizeCooldownMinutes = 60;
    @ConfigDoc("Economy cycles a new chunk needs to become a core (80 = 4 hours at the default cycle). Lost cores stay remembered.")
    public int coreCycles = 80;
    @ConfigDoc("Tax blocks on land that is not yet a core bring this share of their income, %.")
    public int nonCoreTaxPercent = 50;
    @ConfigDoc("Price of the first development level of a city, $; level n costs n times as much.")
    public int developmentCost = 400;
    @ConfigDoc("Highest development a city can buy; tax blocks add up to 5 more on their own (one per two blocks).")
    public int maxDevelopment = 10;
    @ConfigDoc("Tax income of a city's tax blocks per development level, %.")
    public int developmentTaxPercent = 3;
    @ConfigDoc("Unrest (0–100) at which a city's mayor may secede whatever the federal tax.")
    public int unrestSecedeThreshold = 75;
    @ConfigDoc("Prestige moves toward zero by this many tenths of a percent every cycle (2 = 0.2%).")
    public int prestigeDecayPerMille = 2;
    @ConfigDoc("How many in-game days the Ledger tab keeps for its graphs.")
    public int ledgerHistoryDays = 30;

    // ── Statecraft: events, decisions, goals (0.5.1) ─────────────────────
    @ConfigSection("statecraft")
    @ConfigDoc("Events, decisions and goals from datapacks. Off: none fire, none can be taken, ranks stay as they are.")
    public boolean statecraftEnabled = true;
    @ConfigDoc("The reform tree: knowledge points every cycle, reforms that give the country lasting bonuses.")
    public boolean technologiesEnabled = true;
    @ConfigDoc("At least this many economy cycles between two events of one country (10 = 30 minutes).")
    public int eventMinGapCycles = 10;
    @ConfigDoc("Cycles the leader has to answer an event before its default option happens, unless the event sets its own.")
    public int eventTimeoutCycles = 10;
    @ConfigDoc("Events of one country that may wait for an answer at the same time.")
    public int maxPendingEvents = 2;
    @ConfigDoc("Events fire only while at least one member of the country is online.")
    public boolean eventsNeedOnlineMember = true;
    @ConfigDoc("Scales how often events happen, %: 200 = twice as often, 50 = half as often.")
    public int eventFrequencyPercent = 100;

    // ── Villagers as citizens (0.5.1) ────────────────────────────────────
    @ConfigSection("villagers")
    @ConfigDoc("Vanilla villagers living inside a city become its citizens.")
    public boolean villagerCitizensEnabled = true;
    @ConfigDoc("Tax every villager citizen brings its city per economy cycle, $ (before modifiers and the federal tax).")
    public int villagerTaxPerCycle = 2;
    @ConfigDoc("A villager runs in every mayor election of a city with at least villagerCandidateMinVillagers villagers.")
    public boolean villagerCandidates = true;
    @ConfigDoc("Villagers a city needs before a villager runs for mayor there.")
    public int villagerCandidateMinVillagers = 3;

    // ── Ideologies and parties (0.5.2) ───────────────────────────────────
    @ConfigSection("ideologies")
    @ConfigDoc("Ideologies, political views and parties. Off: no ideology effects, no new parties, views are kept.")
    public boolean ideologiesEnabled = true;
    @ConfigDoc("\"classic\": a dozen ideologies with fixed effects. \"dynamic\": a country's ideology is named by the zone of its position among many (ideology_zones in datapacks), and its effects follow the position on each axis.")
    @ConfigChoices({"classic", "dynamic"})
    public String ideologyMode = "classic";
    @ConfigDoc("Price of founding a party, $ from the founder's wallet to the treasury.")
    public int partyCreationCost = 100;
    @ConfigDoc("Most parties one country may have.")
    public int maxPartiesPerCountry = 8;
    @ConfigDoc("Economy cycles before a player may take the test or choose an ideology again.")
    public int ideologyTestCooldownCycles = 20;
    @ConfigDoc("Price of proclaiming an official ideology, $ from the treasury.")
    public int ideologyProclaimCost = 1500;
    @ConfigDoc("Economy cycles between two proclamations of a country.")
    public int ideologyProclaimCooldownCycles = 100;
    @ConfigDoc("Treasury money a printing press costs every economy cycle, $. Without the money it stands idle.")
    public int printingPressCost = 10;

    // ── Guide ────────────────────────────────────────────────────────────
    @ConfigSection("other")
    @ConfigDoc("Give the in-game guide book to every player the first time they join.")
    public boolean giveGuideOnFirstJoin = true;
    @ConfigDoc("From 19 December to 2 January, the birthday of PoliticsMod: fireworks and a memorial medal for every player once a year.")
    public boolean anniversaryGifts = true;

    // ── Updates ──────────────────────────────────────────────────────────
    @ConfigSection("other")
    @ConfigDoc("Once per launch the client asks Modrinth for a newer release of the mod and says so in chat.")
    public boolean checkForUpdates = true;
    @ConfigDoc("On joining a world or a server: a welcome the first time, then a line about supporting the mod on Ko-fi.")
    public boolean showSupportMessage = true;

    // ── Radar ────────────────────────────────────────────────────────────
    @ConfigSection("maps")
    @ConfigDoc("Radar detection radius, chunks.")
    public int radarRangeChunks = 5;
    @ConfigDoc("How often radars check for enemies, ticks.")
    public int radarCheckTicks = 100;

    public static PoliticsConfig get() {
        return instance;
    }

    public long warCooldownMs() {
        return warCooldownMinutes * 60_000L;
    }

    public long electionDurationMs() {
        return electionDurationMinutes * 60_000L;
    }

    public long electionCooldownMs() {
        return electionCooldownMinutes * 60_000L;
    }

    public long lawCooldownMs() {
        return lawChangeCooldownMinutes * 60_000L;
    }

    public long stabilizeCooldownMs() {
        return stabilizeCooldownMinutes * 60_000L;
    }

    /** Loads the config from disk. Returns false if the file is broken (previous values are kept). */
    public static boolean load() {
        Path path = PlatformHelper.getConfigDirectory().resolve(FILE_NAME);

        PoliticsConfig loaded = new PoliticsConfig();
        if (Files.exists(path)) {
            try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                PoliticsConfig fromFile = GSON.fromJson(json, PoliticsConfig.class);
                if (fromFile != null) {
                    loaded = fromFile;
                    // Files from 0.4 and older have no version key
                    loaded.configVersion = json.has("configVersion") ? json.get("configVersion").getAsInt() : 1;
                    loaded.migrate();
                }
            } catch (IOException | JsonParseException | IllegalStateException e) {
                Politicsmod.LOGGER.error("Could not read {} - keeping previous values. Fix the JSON and run /politicsmod reload", path, e);
                return false;
            }
        }

        loaded.validate();
        instance = loaded;
        save(path, loaded);
        return true;
    }

    /**
     * 0.4.1 rebalanced the economy. A server that kept the old defaults gets the new ones; values the owner
     * changed by hand stay as they are.
     */
    private void migrate() {
        if (configVersion < 2) {
            int changed = 0;
            if (countryChunkPrice == 500) { countryChunkPrice = 300; changed++; }
            if (upkeepPerChunk == 10) { upkeepPerChunk = 5; changed++; }
            if (incomePerTaxBlock == 50) { incomePerTaxBlock = 40; changed++; }
            if (maxTaxBlocksPerChunk == 4) { maxTaxBlocksPerChunk = 2; changed++; }
            Politicsmod.LOGGER.info("Config updated to the 0.4.1 economy balance ({} old default values replaced)", changed);
        }
        // The cycle became 3 minutes instead of 8⅓: amounts per cycle shrink so the economy per hour stays the same.
        // Only when the cycle itself was still the default; a server with its own cycle keeps its own amounts.
        if (configVersion < 3 && economyCycleTicks == 10_000) {
            economyCycleTicks = 3_600;
            if (incomePerTaxBlock == 40) incomePerTaxBlock = 16;
            if (upkeepPerChunk == 5) upkeepPerChunk = 2;
            if (embassyIncomeBonus == 100) embassyIncomeBonus = 40;
            if (colonyTaxPerCitizen == 10) colonyTaxPerCitizen = 4;
            if (villageTaxPerVillager == 5) villageTaxPerVillager = 2;
            if (maxLoanCycles == 50) maxLoanCycles = 140;
            Politicsmod.LOGGER.info("Config updated: economy cycle is now 3 minutes, amounts per cycle scaled down to match");
        }
        if (configVersion < 3 && walletHistorySize == 20) walletHistorySize = 50;
        configVersion = CURRENT_VERSION;
    }

    /** Clamps values that would break the economy (division by zero, negative prices). */
    private void validate() {
        startingTreasury       = Math.max(0, startingTreasury);
        countryChunkPrice      = Math.max(0, countryChunkPrice);
        chunkPriceGrowthPercent = clamp(chunkPriceGrowthPercent, 0, 100);
        chunkPriceGrowthStart  = Math.max(0, chunkPriceGrowthStart);
        maxChunkPrice          = Math.max(countryChunkPrice, maxChunkPrice);
        outpostPriceMultiplier = clamp(outpostPriceMultiplier, 1, 100);
        cityChunkPrice         = Math.max(0, cityChunkPrice);
        upkeepPerChunk         = Math.max(0, upkeepPerChunk);
        upkeepFreeChunks       = Math.max(0, upkeepFreeChunks);
        colonyTaxPerCitizen    = Math.max(0, colonyTaxPerCitizen);
        villageTaxPerVillager  = Math.max(0, villageTaxPerVillager);
        villageKeepReputation  = Math.min(villageKeepReputation, villageAnnexReputation);
        annexedVillageTributePercent = clamp(annexedVillageTributePercent, 0, 100);
        economyCycleTicks      = Math.max(20, economyCycleTicks);
        incomePerTaxBlock      = Math.max(0, incomePerTaxBlock);
        maxTaxBlocksPerChunk   = Math.max(1, maxTaxBlocksPerChunk);
        baseMaxBalance         = Math.max(0, baseMaxBalance);
        vaultBalanceBonus      = Math.max(0, vaultBalanceBonus);
        embassyIncomeBonus     = Math.max(0, embassyIncomeBonus);
        warCost                = Math.max(0, warCost);
        warCooldownMinutes     = Math.max(0, warCooldownMinutes);
        tributeRateDefault     = clamp(tributeRateDefault, 0, 100);
        secedeThresholdPercent = clamp(secedeThresholdPercent, 0, 100);
        marketFeePercent       = clamp(marketFeePercent, 0, 100);
        maxListingsPerCountry  = Math.max(1, maxListingsPerCountry);
        maxListingPrice        = Math.max(1, maxListingPrice);
        maxListingsPerPlayer   = Math.max(1, maxListingsPerPlayer);
        walletStartBalance     = Math.max(0, walletStartBalance);
        walletMaxBalance       = Math.max(1, walletMaxBalance);
        walletHistorySize      = clamp(walletHistorySize, 1, 200);
        maxSalary              = Math.max(0, maxSalary);
        maxIncomeTaxPercent    = clamp(maxIncomeTaxPercent, 0, 100);
        defaultIncomeTaxPercent = clamp(defaultIncomeTaxPercent, 0, maxIncomeTaxPercent);
        exchangeRate           = Math.max(1, exchangeRate);
        if (exchangeItem == null) exchangeItem = "minecraft:emerald";
        maxPlotsPerPlayer      = Math.max(0, maxPlotsPerPlayer);
        if (rolePermissions == null) rolePermissions = defaultRolePermissions();
        electionDurationMinutes = Math.max(1, electionDurationMinutes);
        electionCooldownMinutes = Math.max(0, electionCooldownMinutes);
        petitionPercent        = clamp(petitionPercent, 1, 100);
        lawChangeCooldownMinutes = Math.max(0, lawChangeCooldownMinutes);
        martialLawIncomePenaltyPercent = clamp(martialLawIncomePenaltyPercent, 0, 100);
        martialLawSiegeMultiplier = clamp(martialLawSiegeMultiplier, 1, 10);
        freeTradeEmbassyBonusPercent = clamp(freeTradeEmbassyBonusPercent, 0, 1000);
        siegeCost              = Math.max(0, siegeCost);
        siegeHoldSeconds       = Math.max(10, siegeHoldSeconds);
        siegeGraceSeconds      = Math.max(5, siegeGraceSeconds);
        maxSiegesPerCountry    = Math.max(1, maxSiegesPerCountry);
        maxDebt                = Math.max(0, maxDebt);
        maxLoanInterestPercent = clamp(maxLoanInterestPercent, 0, 1000);
        maxLoanCycles          = Math.max(1, maxLoanCycles);
        newsMaxEntries         = clamp(newsMaxEntries, 10, 1000);
        webMapUpdateSeconds    = Math.max(5, webMapUpdateSeconds);
        startingStability      = clamp(startingStability, -3, 3);
        stabilityTaxPercent    = clamp(stabilityTaxPercent, 0, 100);
        stabilityProgressPerLevel = Math.max(1, stabilityProgressPerLevel);
        stabilizeBaseCost      = Math.max(0, stabilizeBaseCost);
        stabilizeProgress      = Math.max(0, stabilizeProgress);
        stabilizeCooldownMinutes = Math.max(0, stabilizeCooldownMinutes);
        coreCycles             = Math.max(0, coreCycles);
        nonCoreTaxPercent      = clamp(nonCoreTaxPercent, 0, 100);
        developmentCost        = Math.max(0, developmentCost);
        maxDevelopment         = clamp(maxDevelopment, 0, 100);
        developmentTaxPercent  = clamp(developmentTaxPercent, 0, 100);
        unrestSecedeThreshold  = clamp(unrestSecedeThreshold, 1, 101);
        prestigeDecayPerMille  = clamp(prestigeDecayPerMille, 0, 1000);
        ledgerHistoryDays      = clamp(ledgerHistoryDays, 2, 365);
        radarRangeChunks       = clamp(radarRangeChunks, 1, 32);
        radarCheckTicks        = Math.max(20, radarCheckTicks);
        partyCreationCost      = Math.max(0, partyCreationCost);
        maxPartiesPerCountry   = clamp(maxPartiesPerCountry, 0, 50);
        ideologyTestCooldownCycles = Math.max(0, ideologyTestCooldownCycles);
        ideologyProclaimCost   = Math.max(0, ideologyProclaimCost);
        ideologyProclaimCooldownCycles = Math.max(0, ideologyProclaimCooldownCycles);
        printingPressCost      = Math.max(0, printingPressCost);
        if (!"dynamic".equalsIgnoreCase(ideologyMode)) ideologyMode = "classic";
    }

    public boolean isDynamicIdeologies() {
        return "dynamic".equalsIgnoreCase(ideologyMode);
    }

    private static java.util.Map<String, java.util.List<String>> defaultRolePermissions() {
        java.util.Map<String, java.util.List<String>> map = new java.util.LinkedHashMap<>();
        map.put("MAYOR", new java.util.ArrayList<>(java.util.List.of("INVITE", "KICK", "CLAIM_CITY", "MANAGE_EMBASSIES",
                "SPEND_TREASURY", "BUY_TERRITORY", "MANAGE_PLOTS", "SELL_FOR_STATE")));
        map.put("CITIZEN", new java.util.ArrayList<>(java.util.List.of("SELL_FOR_STATE")));
        return map;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static void save(Path path, PoliticsConfig config) {
        try {
            Files.createDirectories(path.getParent());
            try (Writer writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
                writer.write(commented(config));
            }
        } catch (IOException e) {
            Politicsmod.LOGGER.error("Could not write {}", path, e);
        }
    }

    // ── Sections, comments and the settings screen ───────────────────────

    /** Section ids in the order of the file and the settings screen. */
    public static final java.util.List<String> SECTIONS = java.util.List.of("territory", "economy", "wallets", "market",
            "diplomacy", "protection", "politics", "realm", "statecraft", "villagers", "ideologies", "settlements", "maps", "other");

    /** English section titles for the file. */
    private static final java.util.Map<String, String> SECTION_TITLES = java.util.Map.ofEntries(
            java.util.Map.entry("territory", "Territory"), java.util.Map.entry("economy", "Economy, exchange and debt"),
            java.util.Map.entry("wallets", "Personal wallets and salaries"), java.util.Map.entry("market", "Market"),
            java.util.Map.entry("diplomacy", "Diplomacy, war and sieges"), java.util.Map.entry("protection", "Protection, plots and roles"),
            java.util.Map.entry("politics", "Elections and laws"), java.util.Map.entry("realm", "Realm: stability, legitimacy, prestige, development"),
            java.util.Map.entry("statecraft", "Events, decisions and goals"), java.util.Map.entry("villagers", "Villagers as citizens"),
            java.util.Map.entry("ideologies", "Ideologies and parties"), java.util.Map.entry("settlements", "Settlement mods (MineColonies, Millénaire)"),
            java.util.Map.entry("maps", "Maps and radar"), java.util.Map.entry("other", "News, guide and updates"));

    /**
     * One value of the config.
     *
     * @param choices words a text value may take, empty for any
     */
    public record Entry(java.lang.reflect.Field field, String section, String doc, String[] choices) {
        public String name() {
            return field.getName();
        }

        public Class<?> type() {
            return field.getType();
        }

        public Object get(PoliticsConfig c) {
            try {
                return field.get(c);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    private static java.util.List<Entry> entries;

    /** Every documented value, in the order of the class. */
    public static java.util.List<Entry> entries() {
        if (entries == null) {
            java.util.List<Entry> list = new java.util.ArrayList<>();
            String section = "other";
            for (java.lang.reflect.Field f : PoliticsConfig.class.getDeclaredFields()) {
                ConfigDoc doc = f.getAnnotation(ConfigDoc.class);
                if (doc == null || java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                ConfigSection sec = f.getAnnotation(ConfigSection.class);
                if (sec != null) section = sec.value();
                ConfigChoices choices = f.getAnnotation(ConfigChoices.class);
                list.add(new Entry(f, section, doc.value(), choices == null ? new String[0] : choices.value()));
            }
            entries = java.util.List.copyOf(list);
        }
        return entries;
    }

    /** The file: JSON with a comment above every value (Gson reads comments in lenient mode). */
    private static String commented(PoliticsConfig config) {
        com.google.gson.JsonObject tree = GSON.toJsonTree(config).getAsJsonObject();
        StringBuilder out = new StringBuilder("{\n");
        comment(out, "PoliticsMod server config. Lines starting with // are comments and are ignored.");
        comment(out, "Change a value, save the file and run /politicsmod reload (or restart). Operators can also edit everything in game: /politicsmod config.");
        comment(out, "Do not change configVersion: it tells the mod which defaults this file was written with.");
        out.append("  \"configVersion\": ").append(config.configVersion);
        for (String section : SECTIONS) {
            boolean first = true;
            for (Entry e : entries()) {
                if (!e.section().equals(section) || !tree.has(e.name())) continue;
                out.append(",\n");
                if (first) {
                    out.append("\n  // ── ").append(SECTION_TITLES.getOrDefault(section, section)).append(" ──\n");
                    first = false;
                }
                comment(out, e.doc() + (e.choices().length > 0 ? " Values: " + String.join(", ", e.choices()) + "." : "")
                        + " Default: " + GSON.toJson(GSON.toJsonTree(e.get(DEFAULTS))).replaceAll("\\s+", " ") + ".");
                out.append("  \"").append(e.name()).append("\": ").append(GSON.toJson(tree.get(e.name())).replace("\n", "\n  "));
            }
        }
        return out.append("\n}\n").toString();
    }

    private static final PoliticsConfig DEFAULTS = new PoliticsConfig();

    /** Adds "  // text" lines, wrapped at about 110 characters. */
    private static void comment(StringBuilder out, String text) {
        StringBuilder line = new StringBuilder();
        String[] words = text.split(" ");
        for (int i = 0; i < words.length; i++) {
            String word = words[i];
            // Keep a short tail ("Default: 2.") on the line instead of leaving it alone below
            int rest = 0;
            for (int k = i; k < words.length; k++) rest += words[k].length() + 1;
            boolean tail = rest <= 16 && line.length() + rest <= 120;
            if (line.length() > 0 && line.length() + word.length() + 1 > 106 && !tail) {
                out.append("  // ").append(line).append('\n');
                line.setLength(0);
            }
            if (line.length() > 0) line.append(' ');
            line.append(word);
        }
        if (line.length() > 0) out.append("  // ").append(line).append('\n');
    }

    /** The current values as compact JSON, for the settings screen. */
    public static String toJson() {
        return new Gson().toJson(instance);
    }

    /** The default values as compact JSON. */
    public static String defaultsJson() {
        return new Gson().toJson(new PoliticsConfig());
    }

    /**
     * Applies values changed in the settings screen (a JSON object of field name -> value), checks them like a
     * loaded file and saves. Returns null when done, otherwise what went wrong.
     */
    public static String apply(String changes) {
        try {
            com.google.gson.JsonObject delta = JsonParser.parseString(changes).getAsJsonObject();
            com.google.gson.JsonObject tree = GSON.toJsonTree(instance).getAsJsonObject();
            java.util.Set<String> known = new java.util.HashSet<>();
            for (Entry e : entries()) known.add(e.name());
            for (java.util.Map.Entry<String, com.google.gson.JsonElement> e : delta.entrySet()) {
                if (known.contains(e.getKey())) tree.add(e.getKey(), e.getValue());
            }
            PoliticsConfig next = GSON.fromJson(tree, PoliticsConfig.class);
            next.configVersion = CURRENT_VERSION;
            next.validate();
            instance = next;
            save(PlatformHelper.getConfigDirectory().resolve(FILE_NAME), next);
            return null;
        } catch (RuntimeException e) {
            return String.valueOf(e.getMessage());
        }
    }
}
