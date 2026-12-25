/*
 * Copyright (c) 2014-2026 Wurst-Imperium and contributors.
 *
 * This source code is subject to the terms of the GNU General Public
 * License, version 3. If a copy of the GPL was not distributed with this
 * file, You can obtain one at: https://www.gnu.org/licenses/gpl-3.0.txt
 *
 * Changed for Brokken Client Utility on 25 December 2026.
 */
package net.wurstclient.hud;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.wurstclient.WurstClient;
import net.wurstclient.clickgui.ClickGui;
import net.wurstclient.clickgui.screens.ClickGuiScreen;
import net.wurstclient.events.GUIRenderListener;

public final class IngameHUD implements GUIRenderListener
{
	private final HackListHUD hackList = new HackListHUD();
	
	@Override
	public void onRenderGUI(GuiGraphicsExtractor extractor, float partialTicks)
	{
		if(!WurstClient.INSTANCE.isEnabled())
			return;
		
		ClickGui clickGui = WurstClient.INSTANCE.getGui();
		
		clickGui.updateColors();
		
		
		// pinned windows
		if(!(WurstClient.MC.gui.screen() instanceof ClickGuiScreen))
			clickGui.renderPinnedWindows(extractor, partialTicks);
	}
	
	public HackListHUD getHackList()
	{
		return hackList;
	}
}
