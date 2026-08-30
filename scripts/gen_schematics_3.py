#!/usr/bin/env python3
"""Tier 5: 5 more small/utility schematics for AI use cases."""
import json
import os

OUT_DIR = os.path.join(os.path.dirname(__file__), '..', 'src', 'main', 'resources', 'voidclient', 'schematics')


def write(name, display_name, category, size_x, size_y, size_z, description, blocks):
    os.makedirs(OUT_DIR, exist_ok=True)
    path = os.path.join(OUT_DIR, name + '.json')
    obj = {
        'name': name, 'displayName': display_name, 'category': category,
        'sizeX': size_x, 'sizeY': size_y, 'sizeZ': size_z,
        'description': description,
        'blocks': [{'x': x, 'y': y, 'z': z, 'block': b} for x, y, z, b in blocks]
    }
    with open(path, 'w') as f:
        json.dump(obj, f, indent=2)
    print(f"Wrote {name}: {len(blocks)} blocks ({size_x}x{size_y}x{size_z}, {os.path.getsize(path) // 1024}KB)")


# STARTER_SHELTER: 5x4x5 dirt floor, oak walls, single torch
def gen_starter_shelter():
    blocks = []
    SX, SY, SZ = 5, 4, 5
    for z in range(SZ):
        for x in range(SX):
            blocks.append((x, 0, z, 'dirt'))
    for y in range(1, 3):
        for z in range(SZ):
            blocks.append((0, y, z, 'oak_planks'))
            blocks.append((SX - 1, y, z, 'oak_planks'))
        for x in range(SX):
            blocks.append((x, y, 0, 'oak_planks'))
            blocks.append((x, y, SZ - 1, 'oak_planks'))
    for z in range(SZ):
        for x in range(SX):
            blocks.append((x, 3, z, 'oak_slab'))
    blocks.append((2, 1, 0, 'air'))
    blocks.append((2, 2, 2, 'torch'))
    write('starter_shelter', 'Starter Shelter', 'shelters', SX, SY, SZ,
          'A minimal 5x4x5 emergency overnight shelter with dirt floor, oak walls, and a torch.',
          blocks)


# MINING_OUTPOST: 7x4x7 with crafting table, furnace, chest, bed
def gen_mining_outpost():
    blocks = []
    SX, SY, SZ = 7, 4, 7
    for z in range(SZ):
        for x in range(SX):
            blocks.append((x, 0, z, 'stone_bricks'))
    for y in range(1, 3):
        for z in range(SZ):
            blocks.append((0, y, z, 'cobblestone'))
            blocks.append((SX - 1, y, z, 'cobblestone'))
        for x in range(SX):
            blocks.append((x, y, 0, 'cobblestone'))
            blocks.append((x, y, SZ - 1, 'cobblestone'))
    for z in range(SZ):
        for x in range(SX):
            blocks.append((x, 3, z, 'stone_brick_slab'))
    for dx, dy, dz, blk in [(3, 1, 0, 'iron_door'), (3, 2, 0, 'iron_door'),
                              (0, 2, 3, 'glass_pane'),
                              (1, 1, 1, 'furnace'), (5, 1, 5, 'crafting_table'),
                              (5, 1, 4, 'chest'), (1, 1, 5, 'red_bed'), (2, 1, 5, 'red_bed'),
                              (3, 3, 3, 'torch'), (3, 3, 6, 'torch')]:
        blocks.append((dx, dy, dz, blk))
    write('mining_outpost', 'Mining Outpost', 'functional', SX, SY, SZ,
          'A 7x4x7 small mining outpost with cobblestone walls, iron door, furnace, crafting table, chest, bed, and torches.',
          blocks)


# FARM_COMPOUND: 11x2x11, 4 connected farm plots in + pattern
def gen_farm_compound():
    blocks = []
    SX, SY, SZ = 11, 2, 11
    for z in range(SZ):
        for x in range(SX):
            blocks.append((x, 0, z, 'farmland'))
            blocks.append((x, 1, z, 'farmland'))
    for z in range(3, 8):
        for x in range(3, 8):
            blocks.append((x, 0, z, 'water'))
            blocks.append((x, 1, z, 'water'))
    for z in range(SZ):
        blocks.append((0, 0, z, 'cobblestone'))
        blocks.append((SX - 1, 0, z, 'cobblestone'))
    for x in range(SX):
        blocks.append((x, 0, 0, 'cobblestone'))
        blocks.append((x, 0, SZ - 1, 'cobblestone'))
    # North plot (wheat)
    for x in range(2, 9):
        blocks.append((x, 0, 1, 'wheat'))
        blocks.append((x, 0, 2, 'wheat'))
    # South plot (carrots)
    for x in range(2, 9):
        blocks.append((x, 0, 8, 'carrots'))
        blocks.append((x, 0, 9, 'carrots'))
    # East plot (potatoes)
    for z in range(2, 9):
        blocks.append((8, 0, z, 'potatoes'))
        blocks.append((9, 0, z, 'potatoes'))
    # West plot (beetroots)
    for z in range(2, 9):
        blocks.append((1, 0, z, 'beetroots'))
        blocks.append((2, 0, z, 'beetroots'))
    blocks.append((10, 0, 10, 'chest'))
    for x, z in [(0, 0), (10, 0), (0, 10), (10, 10)]:
        blocks.append((x, 1, z, 'torch'))
    write('farm_compound', 'Farm Compound', 'functional', SX, SY, SZ,
          'An 11x2x11 4-plot farm compound with central water: wheat N, carrots S, potatoes E, beetroots W.',
          blocks)


# VILLAGE_HOUSE: 7x6x7 plains-village style
def gen_village_house():
    blocks = []
    SX, SY, SZ = 7, 6, 7
    for z in range(SZ):
        for x in range(SX):
            blocks.append((x, 0, z, 'cobblestone'))
    for y in range(1, 5):
        for z in range(SZ):
            blocks.append((0, y, z, 'oak_planks'))
            blocks.append((SX - 1, y, z, 'oak_planks'))
        for x in range(SX):
            blocks.append((x, y, 0, 'oak_planks'))
            blocks.append((x, y, SZ - 1, 'oak_planks'))
    for y in [2, 3]:
        blocks.append((2, y, 0, 'glass_pane'))
        blocks.append((4, y, 0, 'glass_pane'))
        blocks.append((2, y, SZ - 1, 'glass_pane'))
        blocks.append((4, y, SZ - 1, 'glass_pane'))
    blocks.append((3, 1, 0, 'oak_door'))
    blocks.append((3, 2, 0, 'oak_door'))
    for z in range(SZ):
        for x in range(SX):
            blocks.append((x, 5, z, 'oak_slab'))
    blocks.append((1, 1, 1, 'crafting_table'))
    blocks.append((1, 1, 2, 'furnace'))
    blocks.append((1, 1, 5, 'red_bed'))
    blocks.append((2, 1, 5, 'red_bed'))
    blocks.append((3, 4, 3, 'torch'))
    write('village_house', 'Village House', 'shelters', SX, SY, SZ,
          'A 7x6x7 small house in plains-village style: oak walls, glass windows, peaked roof, basic furnishings.',
          blocks)


# BRIDGE_LONG: 3x3x24 stone brick bridge
def gen_bridge_long():
    blocks = []
    SX, SY, SZ = 3, 3, 24
    for z in range(SZ):
        for x in range(SX):
            blocks.append((x, 0, z, 'stone_bricks'))
    for z in range(SZ):
        blocks.append((0, 1, z, 'stone_brick_wall'))
        blocks.append((SX - 1, 1, z, 'stone_brick_wall'))
    for z in [0, SZ // 2, SZ - 1]:
        blocks.append((1, 1, z, 'torch'))
    write('bridge_long', 'Bridge Long', 'decoration', SX, SY, SZ,
          'A 3x3x24 stone brick bridge with side walls and torches at both ends plus the midpoint.',
          blocks)


if __name__ == '__main__':
    gen_starter_shelter()
    gen_mining_outpost()
    gen_farm_compound()
    gen_village_house()
    gen_bridge_long()