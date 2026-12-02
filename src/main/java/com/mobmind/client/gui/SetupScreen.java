package com.mobmind.client.gui;

import com.mobmind.client.setup.SetupAssistant;
import com.mobmind.client.setup.SetupAssistant.Action;
import com.mobmind.client.setup.SetupAssistant.Status;
import com.mobmind.client.setup.SetupAssistant.Step;
import com.mobmind.config.MobMindConfig;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Fork pt-BR: tela do assistente de instalação (Ollama, modelo, vozes, placa de vídeo, RAM, teste).
 * Só desenha o estado do {@link SetupAssistant}; o trabalho pesado roda fora da thread do jogo.
 */
public class SetupScreen extends Screen {
	private static final int BTN_W = 74;
	private final Screen parent;
	private String widgetSignature = "";
	private int ticks;
	private int panelX, panelW, rowsTop, rowH;

	public SetupScreen(Screen parent) {
		super(Component.literal("Assistente do MobMind"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		panelW = Math.min(this.width - 20, 440);
		panelX = (this.width - panelW) / 2;
		rowsTop = 34;
		int steps = SetupAssistant.STEPS.size();
		rowH = Math.max(24, Math.min(32, (this.height - rowsTop - 34) / steps));

		for (int i = 0; i < steps; i++) {
			Step step = SetupAssistant.STEPS.get(i);
			List<Action> actions = SetupAssistant.actionsFor(step);
			int bx = panelX + panelW - BTN_W;
			int by = rowsTop + i * rowH + (rowH - 20) / 2 - 1;
			for (int a = actions.size() - 1; a >= 0; a--) {
				Action action = actions.get(a);
				Button b = Button.builder(Component.literal(action.label()), btn -> {
					action.run().run();
					rebuildWidgets();
				}).bounds(bx, by, BTN_W, 20).build();
				b.active = action.enabled();
				addRenderableWidget(b);
				bx -= BTN_W + 4;
			}
		}

		int y = this.height - 26;
		MobMindConfig cfg = MobMindConfig.get();
		int w = 96;
		int x = this.width / 2 - (w * 4 + 12) / 2;
		addRenderableWidget(Button.builder(Component.literal("Verificar de novo"), b -> SetupAssistant.refresh())
				.bounds(x, y, w, 20).build());
		Button cancel = Button.builder(Component.literal("Cancelar tarefa"), b -> SetupAssistant.cancelJob())
				.bounds(x + (w + 4), y, w, 20).build();
		cancel.active = SetupAssistant.busy();
		addRenderableWidget(cancel);
		addRenderableWidget(Button.builder(Component.literal(cfg.setupAssistantAutoOpen ? "Abrir ao entrar: sim" : "Abrir ao entrar: não"), b -> {
			cfg.setupAssistantAutoOpen = !cfg.setupAssistantAutoOpen;
			MobMindConfig.save();
			rebuildWidgets();
		}).bounds(x + 2 * (w + 4), y, w, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Fechar"), b -> onClose())
				.bounds(x + 3 * (w + 4), y, w, 20).build());

		widgetSignature = signature();
		if (!SetupAssistant.checkedOnce()) SetupAssistant.refresh();
	}

	/** Texto que muda quando os botões precisam mudar (rótulos, ativo/inativo). */
	private static String signature() {
		StringBuilder sb = new StringBuilder();
		sb.append(SetupAssistant.busy()).append(MobMindConfig.get().setupAssistantAutoOpen);
		for (Step s : SetupAssistant.STEPS) {
			sb.append('|').append(s.status());
			for (Action a : SetupAssistant.actionsFor(s)) sb.append(a.label()).append(a.enabled());
		}
		return sb.toString();
	}

	@Override
	public void tick() {
		ticks++;
		if (!signature().equals(widgetSignature)) rebuildWidgets();
		// Enquanto falta algo, confere de novo a cada 8 s (ex.: o Ollama terminou de abrir)
		if (ticks % 160 == 0 && !SetupAssistant.busy() && !SetupAssistant.essentialsReady()) {
			SetupAssistant.refresh();
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		super.extractRenderState(g, mouseX, mouseY, delta);
		g.centeredText(this.font, this.title, this.width / 2, 8, 0xFFFFFFFF);
		g.centeredText(this.font, Component.literal("Prepara a IA e a voz neste PC. Pode fechar: os downloads continuam."),
				this.width / 2, 20, 0xFFAAAAAA);

		List<Step> steps = SetupAssistant.STEPS;
		for (int i = 0; i < steps.size(); i++) {
			Step step = steps.get(i);
			int y = rowsTop + i * rowH;
			int buttons = SetupAssistant.actionsFor(step).size();
			int textX = panelX + 34;
			int textW = panelW - 34 - buttons * (BTN_W + 4) - 4;
			if (i % 2 == 0) g.fill(panelX - 4, y, panelX + panelW + 4, y + rowH - 1, 0x22FFFFFF);

			g.text(this.font, tag(step.status()), panelX, y + 4, color(step.status()));
			g.text(this.font, step.title, textX, y + 3, 0xFFFFFFFF);
			String detail = step.detail();
			String shown = this.font.width(detail) > textW ? this.font.plainSubstrByWidth(detail, textW - 6) + "..." : detail;
			g.text(this.font, shown, textX, y + 14, 0xFFBBBBBB);

			double p = step.progress();
			if (p >= 0 && rowH >= 26) {
				int barY = y + rowH - 5;
				g.fill(textX, barY, textX + textW, barY + 3, 0x55FFFFFF);
				g.fill(textX, barY, textX + (int) (textW * p), barY + 3, 0xFF55CC55);
			}
			// detalhe completo ao passar o mouse, quando não coube
			if (!shown.equals(detail) && mouseX >= textX && mouseX <= textX + textW && mouseY >= y && mouseY < y + rowH) {
				g.setTooltipForNextFrame(this.font.split(Component.literal(detail), 260), mouseX, mouseY);
			}
		}
	}

	private String tag(Status s) {
		return switch (s) {
			case OK -> "[ok]";
			case WARN -> "[!]";
			case MISSING -> "[x]";
			case INFO -> "[i]";
			case CHECKING -> "[..]";
			case WORKING -> new String[]{"[.  ]", "[.. ]", "[...]"}[(ticks / 6) % 3];
		};
	}

	private static int color(Status s) {
		return switch (s) {
			case OK -> 0xFF55FF55;
			case WARN -> 0xFFFFDD55;
			case MISSING -> 0xFFFF5555;
			case INFO -> 0xFF88BBFF;
			case CHECKING, WORKING -> 0xFFCCCCCC;
		};
	}

	@Override
	public void onClose() {
		this.minecraft.setScreenAndShow(parent);
	}
}
