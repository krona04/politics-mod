# Events, Decisions, Goals & Ideologies in Datapacks

Since 0.5.1 every event, decision and goal of PoliticsMod is a JSON file. A server can add its own, change the built-in
ones or switch them off with an ordinary datapack. `/reload` loads the changes.

```
data/<namespace>/politicsmod/events/<name>.json
data/<namespace>/politicsmod/decisions/<name>.json
data/<namespace>/politicsmod/goals/<name>.json
```

The id is `<namespace>:<name>`, for example `politicsmod:good_harvest`. The built-in files are in the mod jar under
`data/politicsmod/politicsmod/`. To change one, put a file with the same path into your datapack. To switch one off,
put `{"enabled": false}` there.

## Texts

Titles, descriptions and option texts are **translation keys**. If a file gives none, these keys are used:

| What | Key |
|---|---|
| Event | `event.<namespace>.<name>.title`, `.desc`, `.option.1`, `.option.2`, … |
| Decision | `decision.<namespace>.<name>.title`, `.desc` |
| Goal | `goal.<namespace>.<name>.title`, `.desc` |

Put the texts in a resource pack, or write plain text instead of a key: `"title": "The King's Hunt"`. An unknown key is
shown as it is written.

Descriptions may use `%1$s` (the country) and `%2$s` (the city of a city event). Titles and option texts should not,
because the news feed shows them without these values.

## Events

```json
{
  "mean_time": 90,
  "cooldown": 120,
  "conditions": [{"type": "cities", "min": 1}],
  "options": [
    {"effects": [{"type": "treasury", "amount": 400}]},
    {"effects": [{"type": "stability", "amount": 20}]}
  ]
}
```

| Field | Meaning | Default |
|---|---|---|
| `mean_time` | Average number of economy cycles until the event happens while its conditions hold (1 cycle = 3 min by default) | 60 |
| `cooldown` | Cycles before the same event can happen again | 120 |
| `once` | Happens only once per country | false |
| `conditions` | When the event can happen | always |
| `city` | The event happens in one city, chosen among those that pass `city_conditions` | false |
| `city_conditions` | Requirements for that city (`city_unrest`, `city_villagers`, `is_capital`, …) | any city |
| `timeout` | Cycles the leader has to answer | `eventTimeoutCycles` from the config |
| `default_option` | Choice (1, 2, …) that happens when nobody answers | the last one |
| `options` | Two or more choices (the dashboard shows up to six): `effects`, optional `conditions` (the choice is greyed out when they fail) and `text` | — |

Events happen only while a member of the country is online (`eventsNeedOnlineMember`), at most `maxPendingEvents`
wait at a time, and at least `eventMinGapCycles` pass between two. `eventFrequencyPercent` scales how often they come.
The leader answers. While the leader is offline, a mayor may answer.

## Decisions

```json
{
  "order": 30,
  "cost": 1500,
  "potential": [{"type": "cities", "min": 2}],
  "conditions": [{"type": "stability", "min": 0}],
  "target_city": true,
  "city_conditions": [{"type": "is_capital", "value": false}],
  "cooldown": 200,
  "effects": [{"type": "capital"}, {"type": "stability", "amount": -20}]
}
```

| Field | Meaning | Default |
|---|---|---|
| `order` | Position in the list | 100 |
| `potential` | When the decision is shown at all | always |
| `conditions` | When it can be taken (shown with ✔/✘) | always |
| `cost` | Treasury money it takes | 0 |
| `target_city` | The leader picks one of the cities (passing `city_conditions`); city effects act on it | false |
| `once` | Can be taken only once | false |
| `cooldown` | Cycles before it can be taken again | 0 |
| `effects` | What it does | — |

## Goals

```json
{
  "order": 90,
  "start": [{"type": "debt", "min": 1}],
  "conditions": [{"type": "debt", "max": 0}],
  "reward": [{"type": "stability", "amount": 20}]
}
```

A goal starts the first time `start` holds (always, if there is no `start`) and is reached when `conditions` hold.
Then `reward` happens once. The dashboard shows the progress of open goals.

## Conditions

A list means "all of these". Numbers take `min`, `max` or `value`:

| Type | Value |
|---|---|
| `stability` | −3…+3 |
| `legitimacy`, `prestige` | 0…100, −100…100 |
| `treasury`, `debt` | $ |
| `chunks`, `cities`, `citizens` (players), `villagers`, `population` (both), `tax_blocks` | count |
| `development` | sum over all cities |
| `max_unrest` | unrest of the most restless city |
| `wars`, `allies`, `embassies` (active) | count |
| `overextension` | % of land that is not yet core |
| `federal_tax` | % |
| `rank` | 0 principality, 1 kingdom, 2 empire |
| `petition` | signatures |
| `villager_mayors` | cities with a villager mayor |
| `parties` | parties of the country |
| `agreement` | % of citizens agreeing with the country's ideology; −1 while too few have views |
| `distant_partners` | embassy partners with a very different ideology |
| `country_age` | cycles since the country was founded (hidden) |
| `city_unrest`, `city_development`, `city_villagers`, `city_chunks` | the event's or decision's city (else the capital) |

Others:

| Type | Fields |
|---|---|
| `law` | `law`: `closed_borders`, `martial_law`, `free_trade`; `value`: true/false |
| `bankrupt`, `election`, `is_capital`, `villager_mayor` | `value`: true/false |
| `flag` | `flag`, `value` (flags set by effects; never shown) |
| `goal_done`, `decision_taken` | `goal` / `decision` id, `value` |
| `election_ready` | no election running and the cooldown is over (hidden) |
| `ideology`, `official_ideology` | `ideology`: id, `value`; the country's (or its proclaimed) ideology |
| `has_official` | `value`: an official ideology is proclaimed (hidden) |
| `axis` | `axis`: `economy`, `diplomacy`, `state`, `society`; `min` and/or `max` (−100…100) |
| `ideology_share` | % of citizens holding `ideology` (without it, the country's own); `min`, `max` |
| `ideologies_enabled` | the server has ideologies switched on (hidden) |
| `any`, `all`, `not` | `conditions`: a list |

Any condition takes `"hidden": true` to keep it out of the explanations.

## Effects

| Type | Fields | What it does |
|---|---|---|
| `treasury` | `amount` and/or `percent` | Money in or out of the treasury; it may go into debt down to `maxDebt` |
| `city_treasury` | `amount` | The city's treasury |
| `stability` | `amount` | Stability progress (100 = one level by default) |
| `legitimacy`, `prestige` | `amount` | Points |
| `modifier` | `modifier`, `value`, `cycles` | A country modifier: `tax_income`, `embassy_income`, `upkeep`, `land_price`, `siege_defense` (%), `unrest` (points in every city); `cycles` 0 = for good |
| `city_modifier` | `modifier` (`unrest` or `tax_income`), `value`, `cycles` | The same for one city |
| `development` | `amount` | Development levels of the city |
| `wallets` | `amount` | Money to (or from) the wallet of every citizen |
| `rank` | `rank` | 0, 1, 2; each rank above principality gives +5% tax and +10% embassy income |
| `capital` | — | Moves the capital to the decision's city |
| `election` | — | Starts a leader election |
| `set_flag`, `clear_flag` | `flag`, `cycles` | Flags for later conditions |
| `news` | `key` | A line in the news feed (`%1$s` country, `%2$s` city) |
| `shift_axis` | `axis`, `amount` | Moves the country along an axis |
| `set_ideology` | `ideology` (or `none`) | Makes an ideology official, free of charge |
| `sway` | `percent` | Villagers move that share of the way toward the country's ideology (negative: away) |

Effects without a city of their own (development, city modifiers, city treasury) act on the event's or decision's
city, else on the capital.

## Ideologies

```
data/<namespace>/politicsmod/ideologies/<name>.json
```

```json
{
  "order": 10,
  "color": "F2C230",
  "position": [40, 50, 50, 40],
  "modifiers": {"embassy_income": 20, "siege_defense": -10},
  "likes": ["free_trade"],
  "dislikes": ["martial_law"]
}
```

| Field | Meaning | Default |
|---|---|---|
| `position` | Four numbers from −100 to 100: economy (market +), diplomacy (world +), state (liberty +), society (progress +) | required |
| `color` | RGB hex for the compass and the map | AAAAAA |
| `modifiers` | What a country of this ideology gets: the modifier names of the `modifier` effect | none |
| `likes`, `dislikes` | Laws that raise or lower legitimacy | none |
| `prestige` | Prestige per cycle in tenths | 0 |
| `min_rank` | Countries need this rank | 0 |
| `flag` | Countries need this flag (the built-in theocracy needs `faith`) | none |
| `order` | Position in the lists | 100 |

Names come from `ideology.<namespace>.<name>.name` and `.desc`, or from `name` and `description` in the file.
`{"enabled": false}` removes a built-in ideology.

## Ideology zones (dynamic mode)

With `ideologyMode: "dynamic"` in the config, ideologies come from zones instead:

```
data/<namespace>/politicsmod/ideology_zones/<name>.json
```

```json
{"order": 98, "economy": [67, 100], "state": [90, 100]}
```

| Field | Meaning | Default |
|---|---|---|
| `economy`, `diplomacy`, `state`, `society` | `[low, high]` on that axis, −100…100 | the whole axis |
| `fallback` | A base zone: used only where no other zone fits | false |
| `color` | RGB hex | worked out from the position |
| `order` | Position in the lists; also wins between zones of the same size | 100 |

A position takes the smallest non-fallback zone that contains it, otherwise the first fallback zone. Positions are
rounded to whole numbers first. The built-in 167 zones cover every position; if yours leave a gap, the closest zone is
used there. Names come from `ideology.<namespace>.<name>.name` or `name`. Zones have no `modifiers`: in this mode the
country's effects follow its position on each axis. Conditions and effects that take an ideology id (`ideology`,
`set_ideology`, …) use zone ids; the 13 classic ids are zones too.

## Reforms (0.5.3)

```
data/<namespace>/politicsmod/technologies/<name>.json
```

```json
{"branch": "treasury", "tier": 2, "cost": 150, "requires": ["census"], "modifiers": {"tax_income": 5, "embassy_income": 5}}
```

| Field | Meaning | Default |
|---|---|---|
| `branch` | Column of the tree: `treasury`, `administration`, `diplomacy`, `military`, `society` or a branch of your own (it gets a column after them, named by `tech.politicsmod.branch.<branch>`) | required |
| `tier` | Row of the tree, 1 at the top | 1 |
| `cost` | Knowledge points it takes | 100 |
| `requires` | Reforms that must be researched first (lines are drawn within a branch; others show in the tooltip) | none |
| `modifiers` | What it gives for good: the modifier names of the `modifier` effect | none |
| `research` | Percent more knowledge points per cycle | 0 |
| `order` | Position within its tier | 100 |

Names come from `tech.<namespace>.<name>.name` and `.desc`, or `name` and `description`. A country gets knowledge points
every cycle: 2, plus one per city, one per two levels of development and one per active embassy; `research` adds
percent on top. The leader picks a reform (`/politicsmod tech research <id>` or the Reforms page of the Decisions
tab); progress on a reform is kept when the leader switches to another.

## Testing

`/politicsmod event fire <id> <country>` (operators) starts an event at once. A file with a mistake is skipped. The
server log says which file and why: `Skipping event mypack:storm: Unknown effect type 'tresury'`.
