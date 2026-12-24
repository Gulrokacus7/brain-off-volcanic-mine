package com.brainoffvm;

import java.awt.Color;
import java.util.Map;
import java.util.WeakHashMap;
import net.runelite.api.DecorativeObject;
import net.runelite.api.GameObject;
import net.runelite.api.GroundObject;
import net.runelite.api.JagexColor;
import net.runelite.api.Model;
import net.runelite.api.Renderable;
import net.runelite.api.Scene;
import net.runelite.api.TextureProvider;
import net.runelite.api.Tile;
import net.runelite.api.WallObject;

/**
 * Darkens the lava while the mine loads, before it is handed to the graphics card. The floor of the mine is scenery: the
 * tiles under it are not drawn.
 */
class LavaDimmer
{
	/** About what the lava looks like, which stands for leaving its colours alone. */
	static final Color OWN_COLOR = new Color(0xE3CD2B);
	static final int NO_TINT = -1;
	/** Hue out of 64, saturation out of 8 and lightness out of 128, packed the way the game does. */
	private static final int HUE_FROM = 6;
	private static final int HUE_TO = 13;
	private static final int LEAST_SATURATION = 4;
	private static final int LEAST_LIGHTNESS = 40;
	/** What the game uses for a corner that is not drawn. */
	private static final int HIDDEN = 12345678;

	/** The game uses a model again for the next load, so keep the colours it came with to start from. */
	private final Map<int[], int[]> originals = new WeakHashMap<>();

	void dim(Scene scene, TextureProvider textures, int percent, Color color)
	{
		int tint = tint(color);
		for (Tile[][] plane : scene.getExtendedTiles())
		{
			for (Tile[] column : plane)
			{
				for (Tile tile : column)
				{
					for (Tile part = tile; part != null; part = part.getBridge())
					{
						dim(part, textures, percent, tint);
					}
				}
			}
		}
	}

	private void dim(Tile tile, TextureProvider textures, int percent, int tint)
	{
		GroundObject ground = tile.getGroundObject();
		if (ground != null)
		{
			dim(ground.getRenderable(), textures, percent, tint);
		}
		WallObject wall = tile.getWallObject();
		if (wall != null)
		{
			dim(wall.getRenderable1(), textures, percent, tint);
			dim(wall.getRenderable2(), textures, percent, tint);
		}
		DecorativeObject decoration = tile.getDecorativeObject();
		if (decoration != null)
		{
			dim(decoration.getRenderable(), textures, percent, tint);
			dim(decoration.getRenderable2(), textures, percent, tint);
		}
		for (GameObject object : tile.getGameObjects())
		{
			if (object != null)
			{
				dim(object.getRenderable(), textures, percent, tint);
			}
		}
	}

	private void dim(Renderable renderable, TextureProvider textures, int percent, int tint)
	{
		if (renderable instanceof Model)
		{
			Model model = (Model) renderable;
			short[] texture = model.getFaceTextures();
			boolean[] lava = new boolean[texture == null ? 0 : texture.length];
			for (int i = 0; i < lava.length; i++)
			{
				lava[i] = texture[i] != -1 && isLava(textures.getDefaultColor(texture[i]));
			}
			dim(model.getFaceColors1(), lava, percent, tint);
			dim(model.getFaceColors2(), lava, percent, tint);
			dim(model.getFaceColors3(), lava, percent, tint);
		}
	}

	/** A face with a lava texture only has a lightness of its own, so it cannot be told by its colour. */
	void dim(int[] colors, boolean[] textured, int percent, int tint)
	{
		if (colors == null)
		{
			return;
		}
		int[] original = originals.get(colors);
		for (int i = 0; i < colors.length; i++)
		{
			int color = original == null ? colors[i] : original[i];
			boolean fromTexture = i < textured.length && textured[i];
			if (fromTexture || isLava(color))
			{
				if (original == null)
				{
					original = colors.clone();
					originals.put(colors, original);
				}
				colors[i] = darken(fromTexture || tint == NO_TINT ? color : tint | color & 127, percent);
			}
		}
	}

	/** The hue and saturation to use, without a lightness. */
	static int tint(Color color)
	{
		return color == null || (color.getRGB() & 0xFFFFFF) == (OWN_COLOR.getRGB() & 0xFFFFFF) ? NO_TINT
			: JagexColor.rgbToHSL(color.getRGB() & 0xFFFFFF, 1) & 0xFFFF & ~127;
	}

	/** Bright yellow to orange. The rock around it is brown and grey. */
	static boolean isLava(int color)
	{
		int hue = color >> 10 & 63;
		return color >= 0 && color != HIDDEN && hue >= HUE_FROM && hue <= HUE_TO
			&& (color >> 7 & 7) >= LEAST_SATURATION && (color & 127) >= LEAST_LIGHTNESS;
	}

	static int darken(int color, int percent)
	{
		if (color < 0 || color == HIDDEN)
		{
			return color;
		}
		int lightness = color & 127;
		return color - lightness + Math.max(Math.min(lightness, 2), lightness * (100 - percent) / 100);
	}

	/** Whether any of these pieces of the map, as an instance is put together, is from one of the regions. */
	static boolean isFrom(int[][][] chunks, int... regions)
	{
		for (int[][] plane : chunks)
		{
			for (int[] column : plane)
			{
				for (int chunk : column)
				{
					int region = (chunk >> 14 & 0x3FF) >> 3 << 8 | (chunk >> 3 & 0x7FF) >> 3;
					for (int wanted : regions)
					{
						if (chunk != -1 && region == wanted)
						{
							return true;
						}
					}
				}
			}
		}
		return false;
	}
}
