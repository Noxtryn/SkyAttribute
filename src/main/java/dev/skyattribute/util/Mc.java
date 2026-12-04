package dev.skyattribute.util;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.input.MouseButtonEvent;

/**
 * Where Minecraft 26.2 and 26.3 differ: 26.3 left GLFW, so its mouse buttons have other numbers (left 1, right 3; before 0 and 1) and
 * links are opened with a URI. Everything asks here, so the two versions differ in this file only (the build keeps what fits, see
 * build.gradle). Keys are compared with InputConstants.KEY_... - those are right in both versions.
 */
public final class Mc {
	private Mc() {
	}

	/** The pressed mouse button as this mod counts it everywhere: 0 left, 1 right, 2 middle, 3 and 4 the side buttons (26.2's numbers). */
	public static int button(MouseButtonEvent e) {
		int b = e.button();
		/* #mc26.3
		if (b == InputConstants.MOUSE_BUTTON_LEFT) return 0;
		if (b == InputConstants.MOUSE_BUTTON_RIGHT) return 1;
		if (b == InputConstants.MOUSE_BUTTON_MIDDLE) return 2;
		if (b >= 4) return b - 1;
		#end */
		return b;
	}

	/** Opens a web address in the system's browser. */
	public static void openUri(String url) {
		net.minecraft.util.Util.getPlatform().openUri(url); // #mc26.2
		/* #mc26.3
		try {
			com.mojang.blaze3d.Blaze3D.openUri(java.net.URI.create(url));
		} catch (RuntimeException e) {
			// not an address the system can open
		}
		#end */
	}

	/** A key that is held right now (a key of InputConstants.KEY_...). */
	public static boolean keyDown(int key) {
		return InputConstants.isKeyDown(net.minecraft.client.Minecraft.getInstance().getWindow(), key); // #mc26.2
		//#mc26.3 return InputConstants.isKeyDown(key);
	}
}
