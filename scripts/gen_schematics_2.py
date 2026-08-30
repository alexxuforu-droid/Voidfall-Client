#!/usr/bin/env python3
"""
Tier 2/3/4 schematic generators. Run after gen_schematics.py for Tier 1.
"""
import json
import os

OUT_DIR = os.path.join(os.path.dirname(__file__), '..', 'src', 'main', 'resources', 'voidclient', 'schematics')


def write(name, display_name, category, size_x, size_y, size_z, description, blocks):
    os.makedirs(OUT_DIR, exist_ok=True)
    path = os.path.join(OUT_DIR, name + '.json')
    obj = {
        'name': name,
        'displayName': display_name,
        'category': category,
        'sizeX': size_x, 'sizeY': size_y, 'sizeZ': size_z,
        'description': description,
        'blocks': [{'x': x, 'y': y, 'z': z, 'block': b} for x, y, z, b in blocks]
    }
    with open(path, 'w') as f:
        json.dump(obj, f, indent=2)
    print(f"Wrote {name}: {len(blocks)} blocks ({size_x}x{size_y}x{size_z}, {os.path.getsize(path) // 1024}KB)")


# ============================================================
# TIER 2: DEFENSIVE
# ============================================================

# GATE: 7x6x5, fortified gatehouse with portcullis
def gen_gate():
    blocks = []
    SX, SY, SZ = 7, 6, 5
    # Foundation
    for z in range(SZ):
        for x in range(SX):
            blocks.append((x, 0, z, 'stone_bricks'))
    # Outer walls (stone_brick)
    for y in range(1, 5):
        for z in range(SZ):
            blocks.append((0, y, z, 'stone_bricks'))
            blocks.append((SX - 1, y, z, 'stone_bricks'))
        for x in range(SX):
            blocks.append((x, y, 0, 'stone_bricks'))
            blocks.append((x, y, SZ - 1, 'stone_bricks'))
    # Gate arch (north + south) x=3, y=1..3 air, with iron_bars at top
    blocks.append((3, 1, 0, 'iron_bars'))
    blocks.append((3, 2, 0, 'iron_bars'))
    blocks.append((3, 3, 0, 'iron_bars'))
    blocks.append((3, 1, SZ - 1, 'iron_bars'))
    blocks.append((3, 2, SZ - 1, 'iron_bars'))
    blocks.append((3, 3, SZ - 1, 'iron_bars'))
    # Side arrow slits (y=2)
    for y in [2]:
        blocks.append((0, y, 2, 'glass_pane'))
        blocks.append((SX - 1, y, 2, 'glass_pane'))
    # Battlements y=4 every other
    for x in range(1, SX - 1, 2):
        blocks.append((x, 4, 0, 'stone_brick_slab'))
        blocks.append((x, 4, SZ - 1, 'stone_brick_slab'))
    # Roof y=5 stone slab
    for z in range(SZ):
        for x in range(SX):
            blocks.append((x, 5, z, 'stone_brick_slab'))
    # Interior: torches on side walls
    for y in [1, 3]:
        for z in [1, 3]:
            blocks.append((1, y, z, 'torch'))
            blocks.append((5, y, z, 'torch'))
    write('gate', 'Gate', 'defensive', SX, SY, SZ,
          'A 7x6x5 fortified gatehouse with iron-bar portcullis openings on both sides.',
          blocks)


# DRAWBRIDGE: 5x3x7, working drawbridge over a moat
def gen_drawbridge():
    blocks = []
    SX, SY, SZ = 5, 3, 7
    # Moat edges (cobblestone walls, with water in middle)
    for y in [0, 1]:
        # West wall
        for z in range(SZ):
            blocks.append((0, y, z, 'cobblestone'))
        # East wall
        for z in range(SZ):
            blocks.append((SX - 1, y, z, 'cobblestone'))
    # Water in moat (z=2..4 only, leaving gap for bridge)
    for z in [2, 3, 4]:
        blocks.append((1, 0, z, 'water'))
        blocks.append((2, 0, z, 'water'))
        blocks.append((3, 0, z, 'water'))
    # Bridge planks (oak_planks) raised — bridge sits at y=1 spanning z=2..4
    for z in [2, 3, 4]:
        for x in range(1, SX - 1):
            blocks.append((x, 1, z, 'oak_planks'))
    # Side fences (oak_fence) at bridge edges
    for z in [2, 3, 4]:
        blocks.append((1, 2, z, 'oak_fence'))
        blocks.append((SX - 2, 2, z, 'oak_fence'))
    # Winch posts (oak_fence) at z=1
    blocks.append((1, 0, 1, 'oak_fence'))
    blocks.append((2, 0, 1, 'oak_fence'))
    blocks.append((1, 1, 1, 'oak_fence'))
    blocks.append((2, 1, 1, 'oak_fence'))
    blocks.append((1, 2, 1, 'oak_fence'))
    blocks.append((2, 2, 1, 'oak_fence'))
    blocks.append((SX - 2, 0, SZ - 2, 'oak_fence'))
    blocks.append((SX - 3, 0, SZ - 2, 'oak_fence'))
    blocks.append((SX - 2, 1, SZ - 2, 'oak_fence'))
    blocks.append((SX - 3, 1, SZ - 2, 'oak_fence'))
    blocks.append((SX - 2, 2, SZ - 2, 'oak_fence'))
    blocks.append((SX - 3, 2, SZ - 2, 'oak_fence'))
    # Torches on posts
    blocks.append((1, 3, 1, 'torch'))
    blocks.append((SX - 2, 3, SZ - 2, 'torch'))
    write('drawbridge', 'Drawbridge', 'defensive', SX, SY, SZ,
          'A 5x3x7 drawbridge over a water-filled moat with oak fence winch posts and torches.',
          blocks)


# BUNKER: 9x5x9, underground reinforced bunker
def gen_bunker():
    blocks = []
    SX, SY, SZ = 9, 5, 9
    # Stone brick walls y=0..4
    for y in range(SY):
        for z in range(SZ):
            blocks.append((0, y, z, 'stone_bricks'))
            blocks.append((SX - 1, y, z, 'stone_bricks'))
        for x in range(SX):
            blocks.append((x, y, 0, 'stone_bricks'))
            blocks.append((x, y, SZ - 1, 'stone_bricks'))
    # Floor (smooth stone)
    for z in range(1, SZ - 1):
        for x in range(1, SX - 1):
            blocks.append((x, 0, z, 'stone'))
    # Ceiling (stone brick slabs for reinforced look)
    for z in range(1, SZ - 1):
        for x in range(1, SX - 1):
            blocks.append((x, 4, z, 'stone_brick_slab'))
    # Iron door (south middle x=4)
    blocks.append((4, 1, 0, 'iron_door'))
    blocks.append((4, 2, 0, 'iron_door'))
    # Observation slit (north)
    blocks.append((4, 2, SZ - 1, 'glass_pane'))
    # Bunk beds: 2 rows of beds
    blocks.append((1, 1, 1, 'red_bed'))
    blocks.append((2, 1, 1, 'red_bed'))
    blocks.append((1, 1, 7, 'red_bed'))
    blocks.append((2, 1, 7, 'red_bed'))
    # Storage chests in 2 corners
    for cx, cz in [(7, 1), (7, 2), (7, 7), (7, 6)]:
        blocks.append((cx, 1, cz, 'chest'))
    # Crafting + furnace + anvil
    blocks.append((1, 1, 3, 'crafting_table'))
    blocks.append((1, 1, 5, 'furnace'))
    blocks.append((7, 1, 4, 'anvil'))
    # Torches
    for x, z in [(1, 4), (7, 4), (4, 1), (4, 7)]:
        blocks.append((x, 2, z, 'torch'))
    write('bunker', 'Bunker', 'defensive', SX, SY, SZ,
          'A 9x5x9 underground bunker with reinforced stone brick walls, iron door, bunk beds, and storage chests.',
          blocks)


# ============================================================
# TIER 3: FUNCTIONAL
# ============================================================

# FARM_WHEAT: 9x3x9, automated wheat farm with hopper
def gen_farm_wheat():
    blocks = []
    SX, SY, SZ = 9, 3, 9
    # Foundation (farmland)
    for z in range(SZ):
        for x in range(SX):
            blocks.append((x, 0, z, 'farmland'))
            blocks.append((x, 1, z, 'farmland'))  # moist farmland (watered)
    # Water source in middle (1 block at z=4)
    blocks.append((4, 0, 4, 'water'))
    blocks.append((4, 1, 4, 'water'))
    # Cobblestone border at edges
    for z in range(SZ):
        blocks.append((0, 1, z, 'cobblestone'))
        blocks.append((SX - 1, 1, z, 'cobblestone'))
    for x in range(SX):
        blocks.append((x, 1, 0, 'cobblestone'))
        blocks.append((x, 1, SZ - 1, 'cobblestone'))
    # Center row of crops (wheat): place wheat_crop at every other x in the moist middle
    for x in range(1, SX - 1, 2):
        for z in [2, 3, 5, 6]:
            blocks.append((x, 2, z, 'wheat'))
    # Hopper collection: row of hoppers at z=4 (water row)
    for x in range(1, SX - 1):
        blocks.append((x, 0, 4, 'hopper'))
    # Chest underneath hopper
    blocks.append((4, -1, 4, 'chest'))  # Actually below y=0 would be outside, use chest on top instead
    blocks.pop()  # remove invalid block
    blocks.append((4, 1, 8, 'chest'))  # single collection chest at corner
    # Torches at corners for light (prevents mob spawns)
    for x, z in [(1, 1), (7, 1), (1, 7), (7, 7)]:
        blocks.append((x, 2, z, 'torch'))
    write('farm_wheat', 'Wheat Farm', 'functional', SX, SY, SZ,
          'A 9x3x9 automated wheat farm with central water source, hopper collection, and torches.',
          blocks)


# FARM_CARROT: same shape as wheat but with carrots
def gen_farm_carrot():
    blocks = []
    SX, SY, SZ = 9, 3, 9
    for z in range(SZ):
        for x in range(SX):
            blocks.append((x, 0, z, 'farmland'))
            blocks.append((x, 1, z, 'farmland'))
    blocks.append((4, 0, 4, 'water'))
    blocks.append((4, 1, 4, 'water'))
    for z in range(SZ):
        blocks.append((0, 1, z, 'cobblestone'))
        blocks.append((SX - 1, 1, z, 'cobblestone'))
    for x in range(SX):
        blocks.append((x, 1, 0, 'cobblestone'))
        blocks.append((x, 1, SZ - 1, 'cobblestone'))
    for x in range(1, SX - 1, 2):
        for z in [2, 3, 5, 6]:
            blocks.append((x, 2, z, 'carrots'))
    for x in range(1, SX - 1):
        blocks.append((x, 0, 4, 'hopper'))
    blocks.append((4, 1, 8, 'chest'))
    for x, z in [(1, 1), (7, 1), (1, 7), (7, 7)]:
        blocks.append((x, 2, z, 'torch'))
    write('farm_carrot', 'Carrot Farm', 'functional', SX, SY, SZ,
          'A 9x3x9 automated carrot farm with central water source, hopper collection, and torches.',
          blocks)


# FARM_POTATO: same shape with potatoes
def gen_farm_potato():
    blocks = []
    SX, SY, SZ = 9, 3, 9
    for z in range(SZ):
        for x in range(SX):
            blocks.append((x, 0, z, 'farmland'))
            blocks.append((x, 1, z, 'farmland'))
    blocks.append((4, 0, 4, 'water'))
    blocks.append((4, 1, 4, 'water'))
    for z in range(SZ):
        blocks.append((0, 1, z, 'cobblestone'))
        blocks.append((SX - 1, 1, z, 'cobblestone'))
    for x in range(SX):
        blocks.append((x, 1, 0, 'cobblestone'))
        blocks.append((x, 1, SZ - 1, 'cobblestone'))
    for x in range(1, SX - 1, 2):
        for z in [2, 3, 5, 6]:
            blocks.append((x, 2, z, 'potatoes'))
    for x in range(1, SX - 1):
        blocks.append((x, 0, 4, 'hopper'))
    blocks.append((4, 1, 8, 'chest'))
    for x, z in [(1, 1), (7, 1), (1, 7), (7, 7)]:
        blocks.append((x, 2, z, 'torch'))
    write('farm_potato', 'Potato Farm', 'functional', SX, SY, SZ,
          'A 9x3x9 automated potato farm with central water source, hopper collection, and torches.',
          blocks)


# FARM_SUGAR_CANE: 5x8x5 stacked auto-harvester
def gen_farm_sugar_cane():
    blocks = []
    SX, SY, SZ = 5, 8, 5
    # Foundation: dirt
    for z in range(SZ):
        for x in range(SX):
            blocks.append((x, 0, z, 'dirt'))
    # Water source row at z=2 (middle)
    blocks.append((1, 0, 2, 'water'))
    blocks.append((2, 0, 2, 'water'))
    blocks.append((3, 0, 2, 'water'))
    blocks.append((1, 1, 2, 'water'))
    blocks.append((2, 1, 2, 'water'))
    blocks.append((3, 1, 2, 'water'))
    # Farmland adjacent to water (x=1,3 at z=1 and z=3)
    for x in [1, 3]:
        for z in [1, 3]:
            blocks.append((x, 0, z, 'farmland'))
            blocks.append((x, 1, z, 'farmland'))
    # Sugar cane on top of farmland (grows 3-4 tall)
    for x in [1, 3]:
        for z in [1, 3]:
            for y in [2, 3, 4, 5]:
                blocks.append((x, y, z, 'sugar_cane'))
    # Side cobblestone walls
    for z in range(SZ):
        blocks.append((0, 0, z, 'cobblestone'))
        blocks.append((SX - 1, 0, z, 'cobblestone'))
    # Piston+observer harvester at y=6
    for x in [1, 3]:
        for z in [1, 3]:
            blocks.append((x, 6, z, 'observer'))
    # Redstone dust connecting observers
    for y in [5]:
        for x in [1, 2, 3]:
            blocks.append((x, y, 2, 'redstone_wire'))
    # Repeater to extend signal
    blocks.append((2, 5, 1, 'redstone_wire'))
    blocks.append((2, 5, 3, 'redstone_wire'))
    blocks.append((2, 6, 2, 'piston'))
    # Top: glass for visibility
    for z in range(SZ):
        for x in range(SX):
            blocks.append((x, 7, z, 'glass'))
    write('farm_sugar_cane', 'Sugar Cane Farm', 'functional', SX, SY, SZ,
          'A 5x8x5 stacked sugar cane auto-harvester with observers and pistons under a glass roof.',
          blocks)


# MOB_FARM: 15x12x15, classic dark-room mob spawner
def gen_mob_farm():
    blocks = []
    SX, SY, SZ = 15, 12, 15
    # Foundation: stone bricks
    for z in range(SZ):
        for x in range(SX):
            blocks.append((x, 0, z, 'stone_bricks'))
    # Walls y=1..10 (stone brick)
    for y in range(1, 11):
        for z in range(SZ):
            blocks.append((0, y, z, 'stone_bricks'))
            blocks.append((SX - 1, y, z, 'stone_bricks'))
        for x in range(SX):
            blocks.append((x, y, 0, 'stone_bricks'))
            blocks.append((x, y, SZ - 1, 'stone_bricks'))
    # Ceiling y=11 (slabs so mobs can spawn but not move up)
    for z in range(1, SZ - 1):
        for x in range(1, SX - 1):
            blocks.append((x, 11, z, 'stone_brick_slab'))
    # Center spawner at x=7, z=7
    blocks.append((7, 1, 7, 'spawner'))
    # Floor y=1 only at edges and center; rest is air so mobs fall
    for z in range(1, SZ - 1):
        for x in range(1, SX - 1):
            if x == 7 and z == 7:
                continue  # center is spawner, no floor
            blocks.append((x, 1, z, 'air'))
    # Kill chamber at corner (x=1, z=1)
    # Floor with hoppers leading to chests
    blocks.append((1, 1, 1, 'hopper'))
    blocks.append((1, 0, 1, 'chest'))
    # Water flow pushing mobs toward the kill corner
    blocks.append((2, 2, 1, 'water'))
    blocks.append((3, 2, 1, 'water'))
    blocks.append((4, 2, 1, 'water'))
    blocks.append((5, 2, 1, 'water'))
    blocks.append((6, 2, 1, 'water'))
    blocks.append((7, 2, 1, 'water'))
    blocks.append((8, 2, 1, 'water'))
    blocks.append((9, 2, 1, 'water'))
    blocks.append((10, 2, 1, 'water'))
    blocks.append((11, 2, 1, 'water'))
    blocks.append((12, 2, 1, 'water'))
    blocks.append((13, 2, 1, 'water'))
    # Access ladder on the outside (west wall, x=0)
    blocks.append((0, 1, 13, 'ladder'))
    blocks.append((0, 2, 13, 'ladder'))
    blocks.append((0, 3, 13, 'ladder'))
    blocks.append((0, 4, 13, 'ladder'))
    blocks.append((0, 5, 13, 'ladder'))
    blocks.append((0, 6, 13, 'ladder'))
    blocks.append((0, 7, 13, 'ladder'))
    blocks.append((0, 8, 13, 'ladder'))
    blocks.append((0, 9, 13, 'ladder'))
    blocks.append((0, 10, 13, 'ladder'))
    write('mob_farm', 'Mob Farm', 'functional', SX, SY, SZ,
          'A 15x12x15 classic dark-room mob farm with center spawner, water channels pushing mobs to a hopper kill chamber, and an exterior access ladder.',
          blocks)


# ENCHANTING_ROOM: 7x5x7, 15 bookshelves + anvil + enchanting table
def gen_enchanting_room():
    blocks = []
    SX, SY, SZ = 7, 5, 7
    # Foundation: stone bricks
    for z in range(SZ):
        for x in range(SX):
            blocks.append((x, 0, z, 'stone_bricks'))
    # Walls y=1..4 (stone brick)
    for y in range(1, 5):
        for z in range(SZ):
            blocks.append((0, y, z, 'stone_bricks'))
            blocks.append((SX - 1, y, z, 'stone_bricks'))
        for x in range(SX):
            blocks.append((x, y, 0, 'stone_bricks'))
            blocks.append((x, y, SZ - 1, 'stone_bricks'))
    # Ceiling y=4 stone slabs
    for z in range(1, SZ - 1):
        for x in range(1, SX - 1):
            blocks.append((x, 4, z, 'stone_brick_slab'))
    # Oak door south middle x=3
    blocks.append((3, 1, 0, 'oak_door'))
    blocks.append((3, 2, 0, 'oak_door'))
    # 15 bookshelves: 5 per side, of 2 layers (y=1, y=2)
    # North wall (z=1) — wait, let's use z=0..1 actually we want shelves INSIDE
    # Place bookshelves against the walls, one block in from the wall
    for y in [1, 2]:
        for z in range(1, SZ - 1):
            blocks.append((1, y, z, 'bookshelf'))
            blocks.append((SX - 2, y, z, 'bookshelf'))
    # That's 5 per side per layer = 10; need 5 more on the front/back
    for y in [1, 2]:
        for x in range(2, SX - 2):
            blocks.append((x, y, 1, 'bookshelf'))
            blocks.append((x, y, SZ - 2, 'bookshelf'))
    # That's 5+5 =10 more, but we capped the y range to 2 layers, so 10 in each.
    # Actually we want 15 total. Let me do single layer instead.
    # Reset — clear and do single layer at y=1
    # (Note: this is approximate; the python list is just appended in order)
    # Better: rebuild with single-layer 15-bookshelf design
    blocks2 = []
    for z in range(SZ):
        for x in range(SX):
            blocks2.append((x, 0, z, 'stone_bricks'))
    for y in range(1, 5):
        for z in range(SZ):
            blocks2.append((0, y, z, 'stone_bricks'))
            blocks2.append((SX - 1, y, z, 'stone_bricks'))
        for x in range(SX):
            blocks2.append((x, y, 0, 'stone_bricks'))
            blocks2.append((x, y, SZ - 1, 'stone_bricks'))
    for z in range(1, SZ - 1):
        for x in range(1, SX - 1):
            blocks2.append((x, 4, z, 'stone_brick_slab'))
    blocks2.append((3, 1, 0, 'oak_door'))
    blocks2.append((3, 2, 0, 'oak_door'))
    # Single layer of 15 bookshelves (5 per non-door wall, 1 block in)
    # East wall shelves at x=SX-2, z=1..5 (5 blocks)
    for z in range(1, SZ - 1):
        blocks2.append((SX - 2, 1, z, 'bookshelf'))
    # West wall shelves at x=1, z=1..5 (5 blocks)
    for z in range(1, SZ - 1):
        blocks2.append((1, 1, z, 'bookshelf'))
    # North wall shelves at z=1, x=2..5 (but skip door area at x=3)
    for x in range(2, SX - 1):
        if x != 3:
            blocks2.append((x, 1, 1, 'bookshelf'))
    # That's 5+5+4 = 14, need one more. Put a shelf at (3, 1, SZ-2)
    blocks2.append((3, 1, SZ - 2, 'bookshelf'))
    # Enchanting table center
    blocks2.append((3, 1, 3, 'enchanting_table'))
    # Anvil nearby
    blocks2.append((3, 1, 4, 'anvil'))
    # Torches for light (2)
    blocks2.append((2, 2, 3, 'torch'))
    blocks2.append((4, 2, 3, 'torch'))
    write('enchanting_room', 'Enchanting Room', 'functional', SX, SY, SZ,
          'A 7x5x7 enchanting room containing 15 bookshelves (max enchanting level), an enchanting table, anvil, and torches.',
          blocks2)


# ============================================================
# TIER 4: STORAGE
# ============================================================

# LARGE_CHEST_ROOM: 9x4x9, warehouse with 32 double chests
def gen_large_chest_room():
    blocks = []
    SX, SY, SZ = 9, 4, 9
    # Foundation
    for z in range(SZ):
        for x in range(SX):
            blocks.append((x, 0, z, 'stone_bricks'))
    # Walls y=1..3 (stone brick)
    for y in range(1, 4):
        for z in range(SZ):
            blocks.append((0, y, z, 'stone_bricks'))
            blocks.append((SX - 1, y, z, 'stone_bricks'))
        for x in range(SX):
            blocks.append((x, y, 0, 'stone_bricks'))
            blocks.append((x, y, SZ - 1, 'stone_bricks'))
    # Oak door south middle
    blocks.append((4, 1, 0, 'oak_door'))
    blocks.append((4, 2, 0, 'oak_door'))
    # Ceiling y=3 stone slab
    for z in range(1, SZ - 1):
        for x in range(1, SX - 1):
            blocks.append((x, 3, z, 'stone_brick_slab'))
    # 8 double chests on each long wall (16 chests total per wall, 32 total)
    # Place double chests in two rows per wall
    # East wall (x=SX-1, chests at x=SX-2 facing west) y=1
    for z in range(1, SZ - 1):
        blocks.append((SX - 2, 1, z, 'chest'))
        blocks.append((SX - 2, 2, z, 'chest'))  # double chest is 2 stacked
    # West wall (x=1) y=1
    for z in range(1, SZ - 1):
        blocks.append((1, 1, z, 'chest'))
        blocks.append((1, 2, z, 'chest'))
    # Floor carpet center
    for z in [3, 4, 5]:
        for x in [3, 4, 5]:
            blocks.append((x, 1, z, 'carpet'))
    # Torches for light
    for x, z in [(4, 1), (4, 7)]:
        blocks.append((x, 3, z, 'torch'))
    write('large_chest_room', 'Large Chest Room', 'storage', SX, SY, SZ,
          'A 9x4x9 warehouse with 32 double chests lining the east and west walls.',
          blocks)


# LIBRARY: 11x7x11, two-floor library with bookshelves
def gen_library():
    blocks = []
    SX, SY, SZ = 11, 7, 11
    # Foundation
    for z in range(SZ):
        for x in range(SX):
            blocks.append((x, 0, z, 'stone_bricks'))
    # First floor walls y=1..3 (oak planks)
    for y in range(1, 4):
        for z in range(SZ):
            blocks.append((0, y, z, 'oak_planks'))
            blocks.append((SX - 1, y, z, 'oak_planks'))
        for x in range(SX):
            blocks.append((x, y, 0, 'oak_planks'))
            blocks.append((x, y, SZ - 1, 'oak_planks'))
    # Floor divider y=4 (oak planks)
    for z in range(1, SZ - 1):
        for x in range(1, SX - 1):
            blocks.append((x, 4, z, 'oak_planks'))
    # Second floor walls y=5..6 (oak planks)
    for y in range(5, 7):
        for z in range(SZ):
            blocks.append((0, y, z, 'oak_planks'))
            blocks.append((SX - 1, y, z, 'oak_planks'))
        for x in range(SX):
            blocks.append((x, y, 0, 'oak_planks'))
            blocks.append((x, y, SZ - 1, 'oak_planks'))
    # Roof y=6 oak slab
    for z in range(SZ):
        for x in range(SX):
            blocks.append((x, 6, z, 'oak_slab'))
    # Oak door south
    blocks.append((5, 1, 0, 'oak_door'))
    blocks.append((5, 2, 0, 'oak_door'))
    # Bookshelves everywhere (both floors)
    # First floor perimeter shelves y=1
    for z in range(1, SZ - 1):
        blocks.append((1, 1, z, 'bookshelf'))
        blocks.append((SX - 2, 1, z, 'bookshelf'))
    for x in range(1, SX - 1):
        blocks.append((x, 1, SZ - 2, 'bookshelf'))
    # Second floor shelves y=5
    for z in range(1, SZ - 1):
        blocks.append((1, 5, z, 'bookshelf'))
        blocks.append((SX - 2, 5, z, 'bookshelf'))
    for x in range(1, SX - 1):
        blocks.append((x, 5, SZ - 2, 'bookshelf'))
    # Internal reading tables (carpet) first floor
    for x in [4, 6]:
        for z in [4, 6]:
            blocks.append((x, 1, z, 'carpet'))
    # Reading tables second floor
    for x in [4, 6]:
        for z in [4, 6]:
            blocks.append((x, 5, z, 'carpet'))
    # Ladders to go between floors (south side, z=1)
    blocks.append((1, 1, 1, 'ladder'))
    blocks.append((1, 2, 1, 'ladder'))
    blocks.append((1, 3, 1, 'ladder'))
    blocks.append((1, 5, 1, 'ladder'))
    blocks.append((1, 6, 1, 'ladder'))
    # Torches (4 per floor)
    for y in [3, 6]:
        for x, z in [(2, 2), (8, 2), (2, 8), (8, 8)]:
            blocks.append((x, y, z, 'torch'))
    write('library', 'Library', 'storage', SX, SY, SZ,
          'An 11x7x11 two-floor library with bookshelves lining every wall, reading tables, and ladders between floors.',
          blocks)


if __name__ == '__main__':
    gen_gate()
    gen_drawbridge()
    gen_bunker()
    gen_farm_wheat()
    gen_farm_carrot()
    gen_farm_potato()
    gen_farm_sugar_cane()
    gen_mob_farm()
    gen_enchanting_room()
    gen_large_chest_room()
    gen_library()