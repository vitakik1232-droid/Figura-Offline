package org.figuramc.figura.legacy1710.avatar;

import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;
import org.lwjgl.opengl.GL11;

/**
 * Maps Figura's standard player-rig group names to the matching 1.7.10
 * ModelBiped transforms. Blockbench coordinates are converted by the avatar
 * root matrix before these local pose adjustments are applied.
 */
public enum LegacyVanillaPart {
    HEAD("head", 0f, 0f, 0f),
    BODY("body", 0f, 0f, 0f),
    LEFT_ARM("leftarm", 5f, 2f, 0f),
    RIGHT_ARM("rightarm", -5f, 2f, 0f),
    LEFT_LEG("leftleg", 1.9f, 12f, 0f),
    RIGHT_LEG("rightleg", -1.9f, 12f, 0f);

    private final String normalizedName;
    private final float pivotX;
    private final float pivotY;
    private final float pivotZ;

    LegacyVanillaPart(String normalizedName, float pivotX, float pivotY, float pivotZ) {
        this.normalizedName = normalizedName;
        this.pivotX = pivotX;
        this.pivotY = pivotY;
        this.pivotZ = pivotZ;
    }

    public static LegacyVanillaPart fromGroupName(String name) {
        if (name == null)
            return null;
        String normalized = normalize(name);
        for (LegacyVanillaPart part : values())
            if (part.normalizedName.equals(normalized))
                return part;
        return null;
    }

    public void apply(ModelBiped model) {
        if (model == null)
            return;

        ModelRenderer part;
        switch (this) {
            case HEAD:
                part = model.bipedHead;
                break;
            case BODY:
                part = model.bipedBody;
                break;
            case LEFT_ARM:
                part = model.bipedLeftArm;
                break;
            case RIGHT_ARM:
                part = model.bipedRightArm;
                break;
            case LEFT_LEG:
                part = model.bipedLeftLeg;
                break;
            case RIGHT_LEG:
                part = model.bipedRightLeg;
                break;
            default:
                return;
        }
        if (part == null)
            return;

        // The Blockbench rig already contains the standard pivot position.
        // Move that pivot to the live vanilla position, then apply its rotation.
        GL11.glTranslatef(part.rotationPointX, part.rotationPointY, part.rotationPointZ);
        GL11.glRotatef((float) Math.toDegrees(part.rotateAngleZ), 0f, 0f, 1f);
        GL11.glRotatef((float) Math.toDegrees(part.rotateAngleY), 0f, 1f, 0f);
        GL11.glRotatef((float) Math.toDegrees(part.rotateAngleX), 1f, 0f, 0f);
        GL11.glTranslatef(-pivotX, -pivotY, -pivotZ);
    }

    private static String normalize(String value) {
        StringBuilder result = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (Character.isLetterOrDigit(c))
                result.append(Character.toLowerCase(c));
        }
        return result.toString();
    }
}
