package org.figuramc.figura.utils;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Path;

public final class FileTexture implements TextureHandle, AutoCloseable {

    private final Identifier id;
    private final TextureResources resources;
    private boolean closed;

    private FileTexture(NativeImage image, Identifier id) {
        this.id = id;
        this.resources = TextureResources.from2dImage(id::toString, image);
        image.close();
        Minecraft.getInstance().getTextureManager().registerProvider(id, new ExternalTextureProvider(resources));
    }

    public static FileTexture of(Path path) throws IOException {
        String s = path.toString();
        Identifier resourceLocation = FiguraIdentifier.of("file/" + FiguraIdentifier.formatPath(s));
        return new FileTexture(readImage(path), resourceLocation);
    }

    public static NativeImage readImage(Path path) throws IOException {
        byte[] bytes = IOUtils.readFileBytes(path);
        ByteBuffer wrapper = ByteBuffer.allocateDirect(bytes.length);
        wrapper.put(bytes);
        wrapper.rewind();
        return NativeImage.read(wrapper);
    }

    public Identifier getLocation() {
        return id;
    }

    @Override
    public GpuTextureView textureView() {
        return resources.textureView();
    }

    @Override
    public GpuSampler sampler() {
        return resources.sampler();
    }

    @Override
    public void close() {
        if (closed) return;
        closed = true;
        Minecraft.getInstance().getTextureManager().release(id);
        resources.close();
    }
}
