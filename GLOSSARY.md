# Open Persistence

Logged-out multiplayer players stay in the world as killable stand-ins.

## Language

**Owner**:
Player a **Body** stands in for.
_Avoid_: player (ambiguous with live player), victim

**Body**:
Stand-in left at **Owner**'s logout position; wears **Owner**'s **Loadout**.
_Avoid_: persistent player, corpse, NPC, clone

**Offline save**:
**Owner**'s stored player data while logged out; holds everything except the **Loadout**'s current state.
_Avoid_: player file, dat

**Loadout**:
What a **Body** wears that can change while the **Owner** is away: armour, worn gear. **Body** is authoritative for it.
_Avoid_: equipment, gear snapshot, extra items

**Roster**:
Which **Body** currently stands in for each **Owner**; any other **Body** of that **Owner** is stale.
_Avoid_: registry, ledger

**Claim**:
Exactly-once right to resolve a **Body**: either **Restore** or **Estate** disposal, never both.
_Avoid_: lock, taken

**Hand-off**:
Rules deciding, per lifecycle event, which **Outcome** a **Body** gets.
_Avoid_: manager, session

**Outcome**:
Hand-off verdict: **Restore**, **Dispose**, **Discard**, or none.

**Restore**:
**Outcome**: returning **Owner** gets **Body**'s position, vitals and **Loadout**.

**Dispose**:
**Outcome**: killed **Body**'s **Owner** loses everything to the **Estate**.

**Discard**:
**Outcome**: **Body** removed with no item movement.

**Estate**:
Everything a killed **Body**'s **Owner** held (**Loadout** + **Offline save** items), and where it goes: corpse, grave, or loose drop.
_Avoid_: drops, death loot
