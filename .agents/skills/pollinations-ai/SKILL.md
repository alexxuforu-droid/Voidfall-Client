---
name: pollinations-ai
description: Image generation via Pollinations AI for UI design concepts, texture ideas, and visual assets. Use when you need to generate or refine visual designs, textures, icons, or UI mockups for Voidfall Client.
---

# Pollinations AI — Image Generation for UI/UX Design

## Overview
Pollinations AI provides free, unlimited image generation via simple HTTP API. Use it to generate UI mockups, texture concepts, icon ideas, and visual references for Voidfall Client's retro-futuristic aesthetic.

## API Endpoint
```
GET https://image.pollinations.ai/prompt/{prompt}
```

### Parameters
| Param | Description | Default |
|-------|-------------|---------|
| `prompt` | URL-encoded prompt | required |
| `width` | Image width | 1024 |
| `height` | Image height | 1024 |
| `model` | Model to use | `flux` |
| `seed` | Seed for reproducibility | random |
| `nologo` | Remove watermark | `true` |
| `private` | Don't log prompt | `true` |
| `enhance` | Auto-enhance prompt | `true` |

### Example URLs
```
https://image.pollinations.ai/prompt/retro-futuristic%20Minecraft%20HUD%20design%20with%20cyan%20accents%20on%20dark%20background%2C%20technical%20aesthetic%2C%20glowing%20panels%2C%20holographic%20elements?width=1024&height=1024&model=flux&nologo=true

https://image.pollinations.ai/prompt/voidfall%20client%20Minecraft%20mod%20texture%20pack%20cyan%20teal%20palette%20retro%20futuristic%20block%20textures?width=512&height=512&model=flux&nologo=true
```

## API Key Usage (if needed)
```bash
# Set as environment variable
export POLLINATIONS_API_KEY="your_key_here"

# Or pass in request header
Authorization: Bearer $POLLINATIONS_API_KEY
```

## Voidfall-Specific Prompt Templates

### HUD/Mockups
```
retro-futuristic Minecraft HUD overlay, dark navy background #0a0a1e, cyan accent #00d4aa, glowing panel borders, animated health/hunger bars, module list with pulsing status dots, technical UI aesthetic, holographic elements, grid background, 16:9 aspect ratio
```

### Texture Pack Concepts
```
Minecraft texture pack concept art, voidfall theme, cyan teal palette #00d4aa on dark navy #0a0a1e, retro-futuristic block textures, animated ores with pulsing glow, holographic item icons, technical schematic style, 512x512 texture atlas layout
```

### UI Component Ideas
```
Minecraft mod menu UI, dark theme #0a0a1e background, cyan #00d4aa accents, animated toggle switches with glow, staggered entrance animations, module cards with pulsing status dots, expandable settings panels, search bar with highlight, favorites tab
```

### Main Menu Concepts
```
Voidfall Client main menu, retro-futuristic aesthetic, animated grid background with perspective, floating geometric particles with hue shift, animated title glow with gradient accent lines, 6 main buttons with staggered entrance animations, 4 quick preset buttons, animated status bar with safety indicator
```

## Usage in Development Workflow

### 1. Generate Reference Images
```bash
# Save reference for HUD redesign
curl "https://image.pollinations.ai/prompt/retro-futuristic%20Minecraft%20HUD%20overlay%2C%20dark%20navy%20%230a0a1e%2C%20cyan%20accent%20%2300d4aa%2C%20glowing%20panels%2C%20animated%20health%20hunger%20bars%2C%20module%20list%20with%20pulsing%20dots%2C%20technical%20UI%20aesthetic%2C%20holographic%20elements?width=1920&height=1080&model=flux&nologo=true" -o hud-reference.png
```

### 2. Iterate on Designs
```
# Generate variations
"retro-futuristic Minecraft module card, dark theme, animated toggle switch with cyan glow, expandable settings panel, dependency icons, state machine badge, hover glow border, progress bar"
```

### 3. Texture Pack Generation
```
# Generate texture concepts
"Minecraft texture pack 512x512, voidfall theme, cyan #00d4aa on dark #0a0a1e, animated diamond ore with pulsing glow, holographic item frames, technical schematic style items, cyan accent borders"
```

## Integration with Development

### For UI Development (VoidUI.java, HudOverlay.java)
1. Generate reference images before implementing
2. Use as visual targets for animations/colors
2. Extract color palettes from generated images
3. Match animation timings to reference motion

### For Texture Pack (minecraft-imagegen skill)
1. Generate concept art for blocks/items
2. Use as reference for pixel art creation
3. Ensure palette consistency with voidfall theme

### For Documentation/Presentation
1. Generate hero images for mod page
2. Create animated GIFs from frame sequences
3. Generate social media assets

## Best Practices

### Prompt Engineering
- **Be specific**: Include exact hex colors (`#0a0a1e`, `#00d4aa`, `#00e676`, `#ff5f57`)
- **Style keywords**: `retro-futuristic`, `technical aesthetic`, `holographic`, `cyberpunk`, `technical schematic`
- **Minecraft context**: Always mention `Minecraft`, `mod`, `texture pack`, `HUD`, `overlay`
- **Animation cues**: `animated`, `pulsing`, `staggered entrance`, `staggered animation`, `pulse`, `glow`

### Negative Prompts (what to avoid)
- `purple gradients`, `generic AI art`, `Inter font`, `Space Grotesk`, `flat design`, `minimalist`, `flat UI`, `material design`, `bootstrap`, `cookie-cutter`

### Recommended Models
- `flux` - Best quality, good with technical prompts
- `gptimage` - Good for UI mockups
- `midjourney` - Not available via Pollinations directly

## Integration Example (Java)

```java
// Simple HTTP client for Pollinations
public class PollinationsClient {
    private static final String BASE_URL = "https://image.pollinations.ai/prompt/";
    
    public static String buildUrl(String prompt, int width, int height) {
        String encoded = URLEncoder.encode(prompt, StandardCharsets.UTF_8);
        return BASE_URL + encoded + "?width=" + width + "&height=" + height + 
               "&model=flux&nologo=true&enhance=true";
    }
    
    public static void downloadImage(String prompt, Path output, int width, int height) 
            throws IOException {
        String url = buildUrl(prompt, width, height);
        try (var in = new URL(url).openStream()) {
            Files.copy(in, output, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
```

## Voidfall-Specific Prompt Library

### HUD Panels
| Component | Prompt |
|-----------|--------|
| Health Bar | `animated health bar Minecraft HUD, dark background, cyan to green gradient, pulsing glow on low health, 5px height, rounded ends` |
| Module Panel | `Minecraft HUD module list, dark panel, cyan accent, pulsing status dots, staggered entrance, state machine badges` |
| Safety Indicator | `safety status indicator, hazard levels CRITICAL/HIGH/MED/SAFE, pulsing colors red/orange/yellow/green` |

### Main Menu
| Element | Prompt |
|---------|--------|
| Title | `VOIDFALL CLIENT logo, retro-futuristic, cyan glow animation, gradient accent line` |
| Buttons | `Minecraft mod menu buttons, dark theme, cyan accent, hover glow, staggered entrance, icons + title + subtitle` |
| Presets | `quick preset buttons: PvP, Mining, Farm AFK, Stop All, hover glow, entrance stagger` |

### Texture Pack
| Asset | Prompt |
|-------|--------|
| Diamond Ore | `animated diamond ore texture, pulsing cyan glow, 32x32, technical schematic style` |
| Voidfall Wand | `blaze rod retexture, cyan glow, holographic particles, reticle crosshair` |
| Module Icons | `holographic module icons, cyan on transparent, 16x16, technical style` |

## API Limits & Considerations
- **Rate limit**: Generous free tier, but be respectful
- **Image size**: Max 2048x2048 for flux
- **Caching**: Cache generated images locally
- **Attribution**: Not required but appreciated

## Integration with Voidfall Skills
- Use with `design-taste-frontend` for anti-slop validation
- Use with `frontend-ui-ux` for design direction
- Use with `ux-toolkit` → `game-ui-reviewer` for HUD validation
- Use with `minecraft-imagegen` for texture pack generation

---

**API Key**: Set `POLLINATIONS_API_KEY` environment variable or pass in code.
**Base URL**: `https://image.pollinations.ai/prompt/`
**Recommended Model**: `flux` for quality, `gptimage` for UI mockups