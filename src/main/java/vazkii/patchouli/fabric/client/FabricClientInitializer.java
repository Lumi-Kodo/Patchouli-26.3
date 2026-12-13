package vazkii.patchouli.fabric.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.gui.screens.TitleScreen;
import vazkii.patchouli.api.PatchouliAPI;
import net.fabricmc.fabric.api.client.recipe.v1.sync.ClientRecipeSynchronizedEvent;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.client.renderer.item.ItemModels;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperties;
import net.minecraft.server.packs.PackType;

import vazkii.patchouli.client.base.*;
import vazkii.patchouli.client.book.BookContentResourceListenerLoader;
import vazkii.patchouli.client.book.BookReloadHook;
import vazkii.patchouli.client.book.ClientBookRegistry;
import vazkii.patchouli.client.handler.BookRightClickHandler;
import vazkii.patchouli.client.handler.MultiblockVisualizationHandler;
import vazkii.patchouli.client.hud.BookOverlayHud;
import vazkii.patchouli.client.hud.MultiblockProgressHud;
import vazkii.patchouli.client.multiblock.MultiblockPiPRenderer;
import vazkii.patchouli.fabric.network.FabricMessageOpenBookGui;
import vazkii.patchouli.fabric.network.FabricMessageReloadBookContents;
import vazkii.patchouli.network.MessageOpenBookGui;
import vazkii.patchouli.network.MessageReloadBookContents;

public class FabricClientInitializer implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ClientBookRegistry.INSTANCE.init();
		PersistentData.setup();
		ClientTickEvents.END_CLIENT_TICK.register(ClientTicker::endClientTick);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ClientAdvancements.playerLogout());
		// CI-only startup probe; never active in a normal game.
		if ("1".equals(System.getenv("PATCHOULI_SMOKE_TEST"))) {
			final int[] titleTicks = {0};
			ClientTickEvents.END_CLIENT_TICK.register(client -> {
				if (client.gui != null && client.gui.screen() instanceof TitleScreen) {
					if (++titleTicks[0] == 40) PatchouliAPI.LOGGER.info("PATCHOULI_SMOKE_TITLE_OK");
				} else titleTicks[0] = 0;
			});
		}
		HudElementRegistry.attachElementAfter(VanillaHudElements.CROSSHAIR, BookOverlayHud.ID, BookOverlayHud::extractRenderState);
		HudElementRegistry.attachElementBefore(VanillaHudElements.BOSS_BAR, MultiblockProgressHud.ID, MultiblockProgressHud::extractRenderState);
		UseBlockCallback.EVENT.register(BookRightClickHandler::onRightClick);
		UseBlockCallback.EVENT.register(MultiblockVisualizationHandler.INSTANCE::onPlayerInteract);
		ClientTickEvents.END_CLIENT_TICK.register(MultiblockVisualizationHandler.INSTANCE::onClientTick);
		ClientPlayNetworking.registerGlobalReceiver(MessageOpenBookGui.TYPE, FabricMessageOpenBookGui::handle);
		ClientPlayNetworking.registerGlobalReceiver(MessageReloadBookContents.TYPE, FabricMessageReloadBookContents::handle);

		ItemModels.ID_MAPPER.put(BookModel.Unbaked.ID, BookModel.Unbaked.MAP_CODEC);
		RangeSelectItemModelProperties.ID_MAPPER.put(BookCompletionModelProperty.ID, BookCompletionModelProperty.MAP_CODEC);

		ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(BookContentResourceListenerLoader.ID, BookContentResourceListenerLoader.INSTANCE);
		ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(BookReloadHook.ID, BookReloadHook.INSTANCE);

		ClientRecipeSynchronizedEvent.EVENT.register((minecraft, synchronizedRecipes) -> {
			ClientRecipes.INSTANCE.receivedRecipes(synchronizedRecipes.recipes());
		});
		// 26.2: features must be submitted before the frame is prepared, so use COLLECT_SUBMITS
		LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
			MultiblockVisualizationHandler.INSTANCE.onSubmitLevelFeatures(context.submitNodeCollector(), context.levelState().cameraRenderState.pos);
		});
		PictureInPictureRendererRegistry.register(ctx -> new MultiblockPiPRenderer());
	}
}
