package br.com.identidadeoffroad.gopro;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A câmera manda os menus só em inglês. Aqui eles viram português. Java puro, testado com o menu real da HERO7 Black. */
final class Nomes {
    private static final Map<String, String> M = new HashMap<>();
    static {
        String[] s = {
                // modos
                "Video", "Vídeo", "Photo", "Foto", "Single", "Foto", "Single Photo", "Foto", "Continuous", "Foto contínua",
                "Night", "Foto noturna", "Night Photo", "Foto noturna", "Burst", "Sequência de fotos", "Burst Photo", "Sequência de fotos",
                "Looping", "Gravação contínua", "Time Lapse Video", "Vídeo acelerado", "Time Warp Video", "Vídeo acelerado estável",
                "TimeWarp Video", "Vídeo acelerado estável", "Time Lapse Photo", "Fotos com intervalo",
                "Night Lapse", "Fotos noturnas com intervalo", "Night Lapse Photo", "Fotos noturnas com intervalo",
                "Multishot", "Várias fotos", "Video + Photo", "Vídeo + foto", "Video Mode", "Modo vídeo", "Photo Mode", "Modo foto",
                "Multi-shot Mode", "Modo várias fotos", "Broadcast Mode", "Modo transmissão", "Broadcast", "Transmissão",
                "Broadcast Record", "Transmitir e gravar", "Record + Broadcast", "Gravar e transmitir", "Playback", "Reprodução", "Setup", "Configuração",
                "FW Update", "Atualização da câmera", "USB MTP", "Cabo USB", "SOS", "SOS", "MEdit", "Edição", "Calibration", "Calibração",
                "Direct Offload", "Envio direto",
                // ajustes de imagem
                "Aspect Ratio", "Proporção da imagem", "Resolution", "Resolução", "Frames Per Second", "Quadros por segundo",
                "Field of View", "Campo de visão", "FOV", "Campo de visão", "Speed", "Velocidade", "Interval", "Intervalo", "Rate", "Quantidade",
                "Low Light", "Pouca luz", "Auto Low Light", "Pouca luz automática", "Video Stabilization", "Estabilização",
                "Protune", "Ajustes avançados", "White Balance", "Balanço de branco", "Color", "Cor", "ISO MIN", "ISO mínimo", "ISO MAX", "ISO máximo",
                "Shutter", "Obturador", "EV Comp", "Compensação de exposição", "Sharpness", "Nitidez", "No Audio Track", "Gravar sem áudio",
                "Clip", "Clipe curto", "SuperPhoto", "Superfoto", "RAW", "Arquivo RAW", "Photo Timer", "Temporizador",
                "Raw Audio Track", "Áudio sem tratamento", "Auto Audio Mode", "Áudio automático", "Wind Only", "Só redução de vento", "Stereo Only", "Só estéreo",
                // preferências
                "Screensaver", "Descanso da tela", "Landscape Lock", "Travar posição da tela", "Default Mode", "Modo ao ligar",
                "Quick Capture", "Captura rápida", "LED", "Luzes", "Front OFF", "Frontal desligada", "GPS", "GPS", "Language", "Idioma da câmera",
                "Voice Control Language", "Idioma do controle por voz", "Voice Control Enable", "Controle por voz", "LCD Brightness", "Brilho da tela",
                "Beeps", "Bipes", "Video Format", "Formato de vídeo", "Video Compression", "Compressão de vídeo", "Compatible", "Compatível",
                "Auto Off", "Desligar sozinha", "Audio Input", "Entrada de áudio", "Standard Mic", "Microfone comum", "Standard Mic+", "Microfone comum+",
                "Powered Mic", "Microfone com alimentação", "Powered Mic+", "Microfone com alimentação+", "Line In", "Entrada de linha",
                "Auto Lock", "Bloqueio automático", "Wake On Voice", "Ligar por voz", "Orientation", "Orientação", "Auto Rotation", "Rotação automática",
                // idiomas
                "English", "Inglês", "Chinese", "Chinês", "German", "Alemão", "Italian", "Italiano", "Spanish", "Espanhol", "Japanese", "Japonês",
                "French", "Francês", "Korean", "Coreano", "Portuguese", "Português", "Russian", "Russo",
                "English - US", "Inglês (EUA)", "English - UK", "Inglês (Reino Unido)", "English - AUS", "Inglês (Austrália)", "English - IN", "Inglês (Índia)",
                "Spanish - NA", "Espanhol (América do Norte)",
                // valores
                "On", "Ligado", "Off", "Desligado", "Auto", "Automático", "High", "Alto", "Medium", "Médio", "Low", "Baixo", "Mute", "Sem som",
                "Wide", "Amplo", "Linear", "Linear", "Narrow", "Estreito", "Superview", "Superamplo", "Native", "Original", "Flat", "Neutra", "GoPro", "GoPro",
                "Max", "Máximo", "None", "Nenhum", "Never", "Nunca", "Up", "Para cima", "Down", "Para baixo", "Default", "Padrão", "HDR Only", "Só HDR",
                "NTSC", "NTSC (30/60 quadros)", "PAL", "PAL (25/50 quadros)", "HEVC", "HEVC (arquivo menor)"};
        for (int i = 0; i < s.length; i += 2) M.put(s[i].toLowerCase(Locale.US), s[i + 1]);
    }
    private static final Pattern TIME = Pattern.compile("([\\d.]+) (sec|second|min|minute|hour)s?", Pattern.CASE_INSENSITIVE);
    private static final Pattern RATE = Pattern.compile("(\\d+) photos? / ([\\d.]+) sec(?:ond)?s?", Pattern.CASE_INSENSITIVE);

    /** Tradução, ou null se o nome for desconhecido. Números e medidas (4K, 1/60, 5500K) ficam iguais. */
    static String find(String n) {
        n = n.trim();
        String r = M.get(n.toLowerCase(Locale.US));
        if (r != null) return r;
        Matcher m = RATE.matcher(n);
        if (m.matches()) return m.group(1) + ("1".equals(m.group(1)) ? " foto" : " fotos") + " em " + m.group(2).replace('.', ',') + " s";
        m = TIME.matcher(n);
        if (m.matches()) {
            String u = m.group(2).toLowerCase(Locale.US);
            u = u.startsWith("s") ? "segundo" : u.startsWith("m") ? "minuto" : "hora";
            return m.group(1).replace('.', ',') + " " + u + (Float.parseFloat(m.group(1)) < 2 ? "" : "s");
        }
        if (n.matches("-?\\d+\\.\\d")) return n.replace('.', ',');
        return n.matches("[-\\d./:%KkXx ]+") ? n : null;
    }

    static String pt(String n) { String r = find(n); return r == null ? n : r; }
}
