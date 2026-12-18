package br.com.identidadeoffroad.gopro;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Nomes que a câmera manda em inglês. O que não estiver aqui aparece como veio. */
final class Nomes {
    private static final Map<String, String> M = new HashMap<>();
    static {
        String[] s = {"video", "Vídeo", "photo", "Foto", "single", "Foto", "night", "Noturna", "night photo", "Noturna", "burst", "Sequência",
                "burst photo", "Sequência", "looping", "Looping", "time lapse video", "Time lapse (vídeo)", "time lapse photo", "Time lapse (foto)",
                "night lapse photo", "Night lapse", "resolution", "Resolução", "frames per second", "Quadros por segundo",
                "field of view", "Campo de visão", "low light", "Pouca luz", "auto low light", "Pouca luz automática", "interval", "Intervalo",
                "video stabilization", "Estabilização", "white balance", "Balanço de branco", "color", "Cor", "sharpness", "Nitidez",
                "shutter", "Obturador", "manual audio control", "Controle de áudio", "ev comp", "Compensação de exposição",
                "lcd brightness", "Brilho da tela", "language", "Idioma", "voice control", "Controle por voz", "beeps", "Bipes",
                "auto off", "Desligamento automático", "orientation", "Orientação", "auto rotation", "Rotação automática",
                "video format", "Formato de vídeo", "gps", "GPS", "on", "Ligado", "off", "Desligado", "auto", "Automático",
                "high", "Alto", "medium", "Médio", "low", "Baixo", "wide", "Amplo", "linear", "Linear", "narrow", "Estreito",
                "never", "Nunca", "up", "Para cima", "down", "Para baixo"};
        for (int i = 0; i < s.length; i += 2) M.put(s[i], s[i + 1]);
    }
    static String pt(String n) { String r = M.get(n.trim().toLowerCase(Locale.US)); return r == null ? n : r; }
}
