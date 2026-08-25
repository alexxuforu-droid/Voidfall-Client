from PIL import Image
import os
pairs = [
 ('voidfall-theme-pack/assets/minecraft/textures/item/blaze_rod.png','wand',8),
 ('voidfall-theme-pack/assets/minecraft/textures/gui/sprites/hud/heart/full.png','heart',12),
 ('voidfall-theme-pack/assets/minecraft/textures/gui/sprites/hud/heart/container.png','heart-cont',12),
 ('voidfall-theme-pack/assets/minecraft/textures/gui/sprites/hud/food/full.png','food',12),
 ('voidfall-theme-pack/assets/minecraft/textures/gui/sprites/hud/armor_full.png','armor',12),
 ('voidfall-theme-pack/assets/minecraft/textures/gui/sprites/hud/crosshair.png','cross',12),
 ('voidfall-theme-pack/assets/minecraft/textures/gui/sprites/widget/button_highlighted.png','btn-hov',2),
 ('voidfall-theme-pack/assets/minecraft/textures/gui/sprites/hud/hotbar_selection.png','hotsel',6),
 ('voidfall-theme-pack/pack.png','logo',2),
]
os.makedirs('qa', exist_ok=True)
for src, name, scale in pairs:
    im = Image.open(src).convert('RGBA')
    bg = Image.new('RGBA', im.size, (10,10,30,255))
    bg.alpha_composite(im)
    bg = bg.resize((im.width*scale, im.height*scale), Image.NEAREST)
    bg.convert('RGB').save('qa/' + name + '.png')
print('QA sheet written:', len(pairs), 'sprites')
