package dev.skyattribute.ui;

import com.mojang.blaze3d.pipeline.RenderPipeline; // #mc26.2
//#mc26.3 import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;

/**
 * Viele einfarbige Rechtecke als EIN GUI-Element (Pipeline GUI, ohne Textur). Karten mit runden Ecken, Schatten,
 * Bedienelemente und Symbole landen so gemeinsam in einem Element statt in hunderten.
 * Die Koordinaten sind schon in GUI-Koordinaten umgerechnet (Pose angewandt), daher Einheitsmatrix beim Bauen.
 * Geprüft an 26.2: ColoredRectangleRenderState baut seine Ecken genauso (addVertexWith2DPose + setColor, 4 pro Quad).
 */
final class ShapeBatch implements GuiElementRenderState {
	private static final Matrix3x2fc IDENTITY = new Matrix3x2f();

	private final float[] q; // x0, y0, x1, y1 je Quad
	private final int[] c;
	private final int n;
	private final ScreenRectangle scissor;
	private final ScreenRectangle bounds;

	ShapeBatch(float[] q, int[] c, int n, ScreenRectangle scissor, ScreenRectangle bounds) {
		this.q = q;
		this.c = c;
		this.n = n;
		this.scissor = scissor;
		this.bounds = bounds;
	}

	@Override
	public void buildVertices(VertexConsumer vc) {
		for (int i = 0; i < n; i++) {
			int o = i * 4;
			float x0 = q[o], y0 = q[o + 1], x1 = q[o + 2], y1 = q[o + 3];
			int col = c[i];
			vc.addVertexWith2DPose(IDENTITY, x0, y0).setColor(col);
			vc.addVertexWith2DPose(IDENTITY, x0, y1).setColor(col);
			vc.addVertexWith2DPose(IDENTITY, x1, y1).setColor(col);
			vc.addVertexWith2DPose(IDENTITY, x1, y0).setColor(col);
		}
	}

	@Override
	public RenderPipeline pipeline() {
		return RenderPipelines.GUI;
	}

	@Override
	public TextureSetup textureSetup() {
		return TextureSetup.noTexture();
	}

	@Override
	public ScreenRectangle scissorArea() {
		return scissor;
	}

	@Override
	public ScreenRectangle bounds() {
		return bounds;
	}
}
