package ru.winlaunch.visuals.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.InputStream;
import net.minecraft.client.renderer.texture.MipmapStrategy;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Start-up screen: the vanilla loading screen reads its logo straight from the game's own files
 * (resource packs are ignored), so the WinProjects logo from our jar is put in its place.
 * If our picture cannot be read, the vanilla logo is left alone.
 */
@Mixin(targets = "net.minecraft.client.gui.screens.LoadingOverlay$LogoTexture")
public class LoadingLogoMixin {
    @Inject(method = "loadContents", at = @At("HEAD"), cancellable = true)
    private void winvisuals$logo(ResourceManager resourceManager, CallbackInfoReturnable<TextureContents> cir) {
        try (InputStream in = LoadingLogoMixin.class.getResourceAsStream("/assets/winvisuals/textures/gui/winprojects_logo.png")) {
            if (in == null) return;
            cir.setReturnValue(new TextureContents(NativeImage.read(in),
                new TextureMetadataSection(true, true, MipmapStrategy.MEAN, 0.0F)));
        } catch (Exception ignored) {
        }
    }
}
