#!/usr/bin/env python3
"""
Generates schematics for Voidfall mod.
Outputs JSON files to src/main/resources/voidclient/schematics/

Each block is {x, y, z, block}. Origin (0,0,0) is the southwest-bottom corner.
Axis: X=east, Y=up, Z=south.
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
        'sizeX': size_x,
        'sizeY': size_y,
        'sizeZ': size_z,
        'description': description,
        'blocks': [{'x': x, 'y': y, 'z': z, 'block': b} for x, y, z, b in blocks]
    }
    with open(path, 'w') as f:
        json.dump(obj, f, indent=2)
    print(f"Wrote {name}: {len(blocks)} blocks ({size_x}x{size_y}x{size_z}, {os.path.getsize(path) // 1024}KB)")
    return path


# ============================================================
# CASTLE: 32x24x32, stone brick, 4 corner towers, courtyard, gatehouse
# ============================================================
def gen_castle():
    blocks = []
    SX, SY, SZ = 32, 24, 32
    for z in range(SZ):
        for x in range(SX):
            blocks.append((x, 0, z, 'stone_bricks'))

    for y in range(1, 11):
        for x in range(SX):
            blocks.append((x, y, 0, 'stone_bricks'))
            blocks.append((x, y, SZ - 1, 'stone_bricks'))
        for z in range(SZ):
            blocks.append((SX - 1, y, z, 'stone_bricks'))
            blocks.append((0, y, z, 'stone_bricks'))

    arrow_x = [(x, 5, 0) for x in range(2, SX - 2, 4)]
    arrow_x += [(x, 5, SZ - 1) for x in range(2, SX - 2, 4)]
    arrow_z = [(SX - 1, 5, z) for z in range(2, SZ - 2, 4)]
    arrow_z += [(0, 5, z) for z in range(2, SZ - 2, 4)]
    for x, y, z in arrow_x:
        blocks.append((x, y, z, 'glass_pane'))
    for x, y, z in arrow_z:
        blocks.append((x, y, z, 'glass_pane'))

    tower_positions = [
        (1, 1, 5, 5),
        (SX - 6, 1, 1, 5),
        (SX - 6, 1, SZ - 6, SZ - 2),
        (1, 1, SZ - 6, SZ - 2),
    ]
    for tx0, _, tz0, tz1 in tower_positions:
        tx1 = tx0 + 4
        for y in range(1, 23):
            for z in range(tz0, tz1 + 1):
                blocks.append((tx0, y, z, 'stone_bricks'))
                blocks.append((tx1, y, z, 'stone_bricks'))
            for x in range(tx0, tx1 + 1):
                blocks.append((x, y, tz0, 'stone_bricks'))
                blocks.append((x, y, tz1, 'stone_bricks'))

    for tx0, _, tz0, tz1 in tower_positions:
        tx1 = tx0 + 4
        for z in range(tz0, tz1 + 1):
            for x in range(tx0, tx1 + 1):
                blocks.append((x, 23, z, 'stone_brick_slab'))

    for tx0, _, tz0, tz1 in tower_positions:
        tx1 = tx0 + 4
        cx, cz = tx0 + 2, tz0 + 2
        for y in range(1, 22):
            blocks.append((cx, y, cz, 'ladder'))

    for tx0, _, tz0, tz1 in tower_positions:
        tx1 = tx0 + 4
        for z in range(tz0, tz1 + 1):
            for x in range(tx0, tx1 + 1):
                if (x + z) % 2 == 0:
                    blocks.append((x, 24, z, 'stone_brick_slab'))

    for x in range(0, SX, 2):
        if 1 <= x <= 5 or (SX - 6) <= x <= (SX - 2):
            continue
        blocks.append((x, 11, 0, 'stone_brick_slab'))
        blocks.append((x, 11, SZ - 1, 'stone_brick_slab'))
    for z in range(0, SZ, 2):
        if 1 <= z <= 5 or (SZ - 6) <= z <= (SZ - 2):
            continue
        blocks.append((0, 11, z, 'stone_brick_slab'))
        blocks.append((SX - 1, 11, z, 'stone_brick_slab'))

    # Gatehouse doorway gap (south wall)
    blocks.append((15, 1, 31, 'air'))
    blocks.append((16, 1, 31, 'air'))

    # Inner courtyard floor
    for z in range(7, SZ - 7):
        for x in range(7, SX - 7):
            blocks.append((x, 1, z, 'stone_bricks'))

    # Throne room walls (north building)
    for y in range(2, 7):
        for z in range(7, 15):
            blocks.append((10, y, z, 'stone_bricks'))
            blocks.append((21, y, z, 'stone_bricks'))
        for x in range(10, 22):
            blocks.append((x, y, 7, 'stone_bricks'))
            blocks.append((x, y, 14, 'stone_bricks'))
    for z in range(7, 15):
        for x in range(10, 22):
            blocks.append((x, 7, z, 'stone_brick_slab'))
    blocks.append((15, 2, 10, 'red_wool'))
    blocks.append((15, 3, 10, 'red_wool'))
    blocks.append((15, 2, 14, 'oak_door'))
    blocks.append((15, 3, 14, 'oak_door'))
    blocks.append((16, 2, 14, 'oak_door'))
    blocks.append((16, 3, 14, 'oak_door'))

    # Banners inside throne room
    for y in range(2, 7, 2):
        for z in [9, 12]:
            blocks.append((11, y, z, 'red_carpet'))
            blocks.append((20, y, z, 'red_carpet'))

    # Fountain in courtyard center
    fx, fz = SX // 2, SZ // 2
    for dy in range(0, 2):
        for dz in range(-1, 2):
            for dx in range(-1, 2):
                blocks.append((fx + dx, 2 + dy, fz + dz, 'stone_bricks'))
    blocks.append((fx, 2, fz, 'water'))
    blocks.append((fx + 1, 2, fz, 'water'))
    blocks.append((fx, 2, fz + 1, 'water'))

    # Lighting
    torch_positions = []
    for tx0, _, tz0, tz1 in tower_positions:
        tx1 = tx0 + 4
        torch_positions.append((tx0 + 1, 4, tz0 + 1))
        torch_positions.append((tx1 - 1, 4, tz1 - 1))
        torch_positions.append((tx0 + 1, 15, tz0 + 1))
        torch_positions.append((tx1 - 1, 15, tz1 - 1))
    for pos in [(11, 2, 9), (20, 2, 9), (11, 2, 12), (20, 2, 12), (15, 6, 10), (16, 6, 10)]:
        torch_positions.append(pos)
    for x in [10, 21]:
        for z in [8, 23]:
            torch_positions.append((x, 2, z))
    for z in [10, 21]:
        for x in [8, 23]:
            torch_positions.append((x, 2, z))

    for x, y, z in torch_positions:
        if 0 <= x < SX and 0 <= y < SY and 0 <= z < SZ:
            blocks.append((x, y, z, 'torch'))

    write('castle', 'Castle', 'shelters', SX, SY, SZ,
          'A large stone castle with 4 corner towers, central courtyard, gatehouse, throne room, and arrow slits. The flagship build.',
          blocks)


# ============================================================
# MEDIUM HOUSE: 9x7x9, oak planks walls, cobblestone floor, glass windows
# ============================================================
def gen_medium_house():
    blocks = []
    SX, SY, SZ = 9, 7, 9
    # Foundation: full floor at y=0 (cobblestone)
    for z in range(SZ):
        for x in range(SX):
            blocks.append((x, 0, z, 'cobblestone'))
    # Walls y=1..4 (oak planks, hollow)
    for y in range(1, 5):
        for z in range(SZ):
            blocks.append((0, y, z, 'oak_planks'))
            blocks.append((SX - 1, y, z, 'oak_planks'))
        for x in range(SX):
            blocks.append((x, y, 0, 'oak_planks'))
            blocks.append((x, y, SZ - 1, 'oak_planks'))
    # Windows (glass panes) at y=2 and y=3
    for y in [2, 3]:
        blocks.append((2, y, 0, 'glass_pane'))
        blocks.append((3, y, 0, 'glass_pane'))
        blocks.append((5, y, 0, 'glass_pane'))
        blocks.append((6, y, 0, 'glass_pane'))
        blocks.append((2, y, SZ - 1, 'glass_pane'))
        blocks.append((3, y, SZ - 1, 'glass_pane'))
        blocks.append((5, y, SZ - 1, 'glass_pane'))
        blocks.append((6, y, SZ - 1, 'glass_pane'))
    # Door (oak door) at x=4, z=0
    blocks.append((4, 1, 0, 'oak_door'))
    blocks.append((4, 2, 0, 'oak_door'))
    # Roof (oak slabs) y=5
    for z in range(SZ):
        for x in range(SX):
            blocks.append((x, 5, z, 'oak_slab'))
    # Roof apex y=6 (only the centerline)
    for z in range(SZ):
        blocks.append((4, 6, z, 'oak_slab'))
    # Interior: bed, crafting table, furnace, chest, torches
    blocks.append((1, 1, 1, 'crafting_table'))
    blocks.append((7, 1, 7, 'furnace'))
    blocks.append((7, 1, 6, 'chest'))
    blocks.append((1, 1, 7, 'red_bed'))  # bed foot
    blocks.append((2, 1, 7, 'red_bed'))  # bed head
    blocks.append((4, 4, 4, 'torch'))
    blocks.append((4, 4, 7, 'torch'))
    blocks.append((7, 4, 4, 'torch'))
    blocks.append((1, 4, 4, 'torch'))
    write('medium_house', 'Medium House', 'shelters', SX, SY, SZ,
          'A roomy 9x7x9 family home with oak walls, glass windows, interior furnishings, and a shingle roof.',
          blocks)


# ============================================================
# COTTAGE: 8x6x8, cozy thatched cottage
# ============================================================
def gen_cottage():
    blocks = []
    SX, SY, SZ = 8, 6, 8
    # Foundation
    for z in range(SZ):
        for x in range(SX):
            blocks.append((x, 0, z, 'cobblestone'))
    # Walls y=1..3 (spruce planks for cottage cottage feel)
    for y in range(1, 4):
        for z in range(SZ):
            blocks.append((0, y, z, 'spruce_planks'))
            blocks.append((SX - 1, y, z, 'spruce_planks'))
        for x in range(SX):
            blocks.append((x, y, 0, 'spruce_planks'))
            blocks.append((x, y, SZ - 1, 'spruce_planks'))
    # Windows
    for y in [2]:
        blocks.append((1, y, 0, 'glass_pane'))
        blocks.append((2, y, 0, 'glass_pane'))
        blocks.append((5, y, 0, 'glass_pane'))
        blocks.append((6, y, 0, 'glass_pane'))
        blocks.append((1, y, SZ - 1, 'glass_pane'))
        blocks.append((2, y, SZ - 1, 'glass_pane'))
        blocks.append((5, y, SZ - 1, 'glass_pane'))
        blocks.append((6, y, SZ - 1, 'glass_pane'))
    # Door (spruce door)
    blocks.append((4, 1, 0, 'spruce_door'))
    blocks.append((4, 2, 0, 'spruce_door'))
    # Thatched roof: spruce stair slabs making a peaked shape
    for y in [4, 5]:
        for z in range(SZ):
            for x in range(SX):
                # Stepped pyramid shape
                if y == 4:
                    # Full slab row
                    blocks.append((x, 4, z, 'spruce_slab'))
                else:
                    # Only edges
                    if x in (0, SX - 1) or z in (0, SZ - 1):
                        blocks.append((x, 5, z, 'spruce_slab'))
    # Chimney (cobblestone) at corner
    for y in range(1, 6):
        blocks.append((7, y, 7, 'cobblestone'))
        blocks.append((7, y, 6, 'cobblestone'))
        blocks.append((6, y, 7, 'cobblestone'))
    # Interior
    blocks.append((1, 1, 1, 'furnace'))
    blocks.append((6, 1, 6, 'crafting_table'))
    blocks.append((6, 1, 1, 'chest'))
    blocks.append((1, 1, 6, 'red_bed'))
    blocks.append((2, 1, 6, 'red_bed'))
    blocks.append((3, 3, 3, 'torch'))
    blocks.append((4, 3, 4, 'torch'))
    write('cottage', 'Cottage', 'shelters',SX, SY, SZ,
          'A cozy 8x6x8 thatched cottage with cobblestone chimney, glass windows, and interior furnishings.',
          blocks)


# ============================================================
# LARGE HOUSE: 13x9x13, two-story villa
# ============================================================
def gen_large_house():
    blocks = []
    SX, SY, SZ = 13, 9, 13
    # Foundation
    for z in range(SZ):
        for x in range(SX):
            blocks.append((x, 0, z, 'stone_bricks'))
    # First floor walls y=1..4 (oak)
    for y in range(1, 5):
        for z in range(SZ):
            blocks.append((0, y, z, 'oak_planks'))
            blocks.append((SX - 1, y, z, 'oak_planks'))
        for x in range(SX):
            blocks.append((x, y, 0, 'oak_planks'))
            blocks.append((x, y, SZ - 1, 'oak_planks'))
    # Windows y=2 on east/west walls
    for y in [2]:
        for z in [3, 4, 5, 7, 8, 9]:
            blocks.append((0, y, z, 'glass_pane'))
            blocks.append((SX - 1, y, z, 'glass_pane'))
    # Door y=1..2 at south middle
    blocks.append((6, 1, 0, 'oak_door'))
    blocks.append((6, 2, 0, 'oak_door'))
    # Second floor divider y=5 (oak planks)
    for z in range(1, SZ - 1):
        for x in range(1, SX - 1):
            blocks.append((x, 5, z, 'oak_planks'))
    # Second floor walls y=6..8 (oak)
    for y in range(6, 9):
        for z in range(SZ):
            blocks.append((0, y, z, 'oak_planks'))
            blocks.append((SX - 1, y, z, 'oak_planks'))
        for x in range(SX):
            blocks.append((x, y, 0, 'oak_planks'))
            blocks.append((x, y, SZ - 1, 'oak_planks'))
    # Second floor windows y=7
    for y in [7]:
        for z in [4, 5, 7, 8]:
            blocks.append((0, y, z, 'glass_pane'))
            blocks.append((SX - 1, y, z, 'glass_pane'))
    # Roof y=9 (oak slab, peaked)
    for z in range(SZ):
        for x in range(SX):
            blocks.append((x, 9, z, 'oak_slab'))
    # Interior first floor: 4 rooms with dividers
    for y in [1, 2, 3]:
        # Inner wall divider at x=6
        for z in range(1, SZ - 1):
            blocks.append((6, y, z, 'oak_planks'))
    # Furnishings
    blocks.append((1, 1, 1, 'crafting_table'))
    blocks.append((2, 1, 1, 'furnace'))
    blocks.append((10, 1, 11, 'furnace'))
    blocks.append((11, 1, 11, 'chest'))
    blocks.append((10, 1, 10, 'chest'))
    blocks.append((1, 1, 11, 'red_bed'))
    blocks.append((2, 1, 11, 'red_bed'))
    blocks.append((10, 1, 1, 'red_bed'))
    blocks.append((11, 1, 1, 'red_bed'))
    # Second floor: bedroom (bed) + study (bookshelves)
    blocks.append((2, 6, 2, 'red_bed'))
    blocks.append((3, 6, 2, 'red_bed'))
    blocks.append((10, 6, 10, 'red_bed'))
    blocks.append((11, 6, 10, 'red_bed'))
    # Bookshelves along walls
    for z in range(1, SZ - 1):
        blocks.append((1, 6, z, 'bookshelf'))
        blocks.append((11, 6, z, 'bookshelf'))
    # Lighting
    for y in [1, 6]:
        for x in [3, 9]:
            for z in [3, 9]:
                blocks.append((x, y, z, 'torch'))
    write('large_house', 'Large House', 'shelters',SX, SY, SZ,
          'A spacious 13x9x13 two-story villa with 4 rooms, glass windows throughout, and a peaked roof.',
          blocks)


# ============================================================
# MANOR: 21x10x21, grand estate with multiple wings
# ============================================================
def gen_manor():
    blocks = []
    SX, SY, SZ = 21, 10, 21
    # Foundation
    for z in range(SZ):
        for x in range(SX):
            blocks.append((x, 0, z, 'stone_bricks'))
    # Outer walls y=1..8 (stone bricks)
    for y in range(1, 9):
        for z in range(SZ):
            blocks.append((0, y, z, 'stone_bricks'))
            blocks.append((SX - 1, y, z, 'stone_bricks'))
        for x in range(SX):
            blocks.append((x, y, 0, 'stone_bricks'))
            blocks.append((x, y, SZ - 1, 'stone_bricks'))
    # Windows on east/west walls (every 4 blocks at y=3, y=5)
    for y in [3, 5]:
        for z in [2, 6, 10, 14, 18]:
            blocks.append((0, y, z, 'glass_pane'))
            blocks.append((SX - 1, y, z, 'glass_pane'))
    # Door (grand oak door) at south middle x=10
    blocks.append((10, 1, 0, 'oak_door'))
    blocks.append((10, 2, 0, 'oak_door'))
    # Roof y=9 (stone brick slab full coverage)
    for z in range(SZ):
        for x in range(SX):
            blocks.append((x, 9, z, 'stone_brick_slab'))
    # Central grand hall: cross-shaped walls at y=1..7
    # Vertical wing at x=10 (north-south)
    for y in range(1, 8):
        for z in range(4, 17):
            blocks.append((10, y, z, 'oak_planks'))
    # Horizontal wing at z=10 (east-west)
    for y in range(1, 8):
        for x in range(4, 17):
            blocks.append((x, y, 10, 'oak_planks'))
    # Doorways through the wing walls
    for y in [1, 2]:
        blocks.append((10, y, 8, 'oak_door'))
        blocks.append((10, y, 12, 'oak_door'))
        blocks.append((8, y, 10, 'oak_door'))
        blocks.append((12, y, 10, 'oak_door'))
    # Wing corner towers (4x4 at corners of wings)
    tower_corners = [(9, 9), (9, 11), (11, 9), (11, 11)]
    for tx, tz in tower_corners:
        for y in range(1, 8):
            blocks.append((tx, y, tz, 'stone_bricks'))
        blocks.append((tx, 8, tz, 'stone_brick_slab'))
    # Furnishings in the 4 wing rooms
    # NW room: dining (table + chairs)
    for dx in [-1, 0, 1]:
        for dz in [-1, 0, 1]:
            blocks.append((4 + dx, 1, 4 + dz, 'oak_fence'))  # chairs as fence posts
    blocks.append((4, 1, 4, 'oak_fence'))
    blocks.append((4, 1, 5, 'oak_fence'))
    blocks.append((5, 1, 5, 'oak_fence'))
    blocks.append((4, 1, 6, 'oak_fence'))
    # NE room: study (bookshelves)
    for y in [1, 2]:
        for z in [4, 5, 6]:
            blocks.append((19, y, z, 'bookshelf'))
            blocks.append((20, y, z, 'bookshelf'))
    # SW: bedroom (bed)
    blocks.append((4, 1, 14, 'red_bed'))
    blocks.append((5, 1, 14, 'red_bed'))
    blocks.append((4, 1, 15, 'chest'))
    # SE: storage (chests)
    blocks.append((15, 1, 15, 'chest'))
    blocks.append((16, 1, 15, 'chest'))
    blocks.append((15, 1, 16, 'chest'))
    blocks.append((16, 1, 16, 'chest'))
    # Grand chandelier in middle (torches in cross)
    for dx, dy, dz in [(10, 7, 10), (9, 7, 10), (11, 7, 10), (10, 7, 9), (10, 7, 11)]:
        blocks.append((dx, dy, dz, 'torch'))
    write('manor', 'Manor', 'shelters', SX, SY, SZ,
          'A grand 21x10x21 estate with 4 wings (dining/study/bedroom/storage), central cross-shaped hall, and stone brick exterior.',
          blocks)


# ============================================================
# FORT: 17x5x17, star fort with bastions
# ============================================================
def gen_fort():
    blocks = []
    SX, SY, SZ = 17, 5, 17
    # Foundation
    for z in range(SZ):
        for x in range(SX):
            blocks.append((x, 0, z, 'stone_bricks'))
    # Walls y=1..4
    for y in range(1, 5):
        for z in range(SZ):
            blocks.append((0, y, z, 'stone_bricks'))
            blocks.append((SX - 1, y, z, 'stone_bricks'))
        for x in range(SX):
            blocks.append((x, y, 0, 'stone_bricks'))
            blocks.append((x, y, SZ - 1, 'stone_bricks'))
    # 4 corner bastions (3x3) taller
    bastion_corners = [(1, 1), (1, SZ - 4), (SX - 4, 1), (SX - 4, SZ - 4)]
    for bx, bz in bastion_corners:
        for y in range(1, 6):  # bastion height
            for z in range(bz, bz + 3):
                blocks.append((bx, y, z, 'stone_bricks'))
                blocks.append((bx + 2, y, z, 'stone_bricks'))
            for x in range(bx, bx + 3):
                blocks.append((x, y, bz, 'stone_bricks'))
                blocks.append((x, y, bz + 2, 'stone_bricks'))
        # Bastion top
        for y in [6]:
            for z in range(bz, bz + 3):
                blocks.append((bx, y, z, 'stone_brick_slab'))
                blocks.append((bx + 2, y, z, 'stone_brick_slab'))
            for x in range(bx, bx + 3):
                blocks.append((x, y, bz, 'stone_brick_slab'))
                blocks.append((x, y, bz + 2, 'stone_brick_slab'))
    # Arrow slits on walls at y=2
    for x in range(4, SX - 4, 4):
        blocks.append((x, 2, 0, 'glass_pane'))
        blocks.append((x, 2, SZ - 1, 'glass_pane'))
    for z in range(4, SZ - 4, 4):
        blocks.append((0, 2, z, 'glass_pane'))
        blocks.append((SX - 1, 2, z, 'glass_pane'))
    # Gate at south middle x=8
    blocks.append((8, 1, 0, 'oak_door'))
    blocks.append((8, 2, 0, 'oak_door'))
    # Battlements at y=4 every other block
    for x in range(2, SX - 2, 2):
        blocks.append((x, 4, 0, 'stone_brick_slab'))
        blocks.append((x, 4, SZ - 1, 'stone_brick_slab'))
    for z in range(2, SZ - 2, 2):
        blocks.append((0, 4, z, 'stone_brick_slab'))
        blocks.append((SX - 1, 4, z, 'stone_brick_slab'))
    # Interior: storage chest in center
    blocks.append((8, 1, 8, 'chest'))
    blocks.append((9, 1, 8, 'chest'))
    blocks.append((8, 1, 9, 'chest'))
    blocks.append((9, 1, 9, 'chest'))
    # Lighting
    for x in [3, 13]:
        for z in [3, 13]:
            blocks.append((x, 1, z, 'torch'))
    for x in [8, 9]:
        for z in [5, 11]:
            blocks.append((x, 4, z, 'torch'))
    write('fort', 'Fort', 'defensive', SX, SY, SZ,
          'A 17x5x17 star fort with 4 corner bastions (taller than walls), arrow slits, battlements, and a south gate.',
          blocks)


if __name__ == '__main__':
    gen_castle()
    gen_medium_house()
    gen_cottage()
    gen_large_house()
    gen_manor()
    gen_fort()