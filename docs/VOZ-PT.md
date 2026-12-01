# Voz em português (fork pt-BR)

O mod usa a biblioteca **sherpa-onnx**, que já vem dentro do `.jar`. Você só precisa baixar
**dois modelos** (não precisa mais baixar os executáveis do sherpa-onnx):

| Função | Modelo | Tamanho aprox. |
|---|---|---|
| Entender sua voz (reconhecimento) | **Parakeet TDT v3** (recomendado, rápido) ou Whisper | Parakeet ~650 MB · Whisper base ~200 MB |
| Voz dos mobs (síntese) | Piper pt-BR | ~65 MB |

## Jeito automático (recomendado)

1. Dê dois cliques em **`instalar-voz-pt.bat`** (na raiz do projeto). Ele baixa e extrai os dois
   modelos em `C:\Users\<você>\MobMind-voz`. Pode rodar de novo sem problema: o que já estiver
   instalado é pulado, e o que estiver incompleto é baixado de novo.
2. Abra o jogo. Ao iniciar (e ao entrar num mundo), o mod procura os modelos em
   `C:\Users\<você>\MobMind-voz` e em `<pasta do jogo>\mobmind-voz` e preenche o Ctrl+K sozinho.

A detecção automática **nunca troca uma configuração que já funciona**: ela só age quando a pasta
está vazia ou aponta para um lugar que não existe mais. Se houver vários modelos, prefere
o Parakeet (depois `whisper-base`, `tiny`, `small`; ignora os `.en`) e a voz `pt_BR`. Se a pasta configurada
estiver dentro de `MobMind-voz`, o mod troca sozinho para um modelo melhor quando você instalar um.

O resto deste guia é o caminho manual, caso prefira.

## 1. Baixar os modelos

Crie uma pasta, por exemplo `C:\MobMind-voz`, e baixe para dentro dela:

**Reconhecimento (escolha um):**
- `parakeet` (recomendado: muito mais rápido no processador; usa ~700 MB de RAM):
  https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8.tar.bz2
- `base` (recomendado; bom equilíbrio entre acerto e velocidade):
  https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-whisper-base.tar.bz2
- `tiny` (PCs bem fracos; erra mais):
  https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-whisper-tiny.tar.bz2

> Use os modelos **sem** `.en` no nome. Os `.en` só entendem inglês.

**Voz dos mobs (escolha uma):**
- https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-pt_BR-faber-medium.tar.bz2
- https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-pt_BR-edresson-low.tar.bz2 (mais leve)

Outras vozes pt-BR podem aparecer na página de modelos de voz:
https://github.com/k2-fsa/sherpa-onnx/releases/tag/tts-models (procure por `pt_BR`).

## 2. Extrair

Os arquivos são `.tar.bz2`. No Windows 10/11, abra o Prompt de Comando na pasta e rode:

```
tar -xf sherpa-onnx-whisper-base.tar.bz2
tar -xf vits-piper-pt_BR-faber-medium.tar.bz2
```

Vai ficar assim:

```
C:\MobMind-voz\
  sherpa-onnx-whisper-base\        (base-encoder.int8.onnx, base-decoder.int8.onnx, base-tokens.txt...)
  vits-piper-pt_BR-faber-medium\   (pt_BR-faber-medium.onnx, tokens.txt, espeak-ng-data\...)
```

Os arquivos `.tar.bz2` podem ser apagados depois.

## 3. Configurar no jogo

Aperte **Ctrl+K** e preencha:

- **Pasta do modelo de reconhecimento:** `C:\MobMind-voz\sherpa-onnx-whisper-base`
- **Pasta do modelo de voz:** `C:\MobMind-voz\vits-piper-pt_BR-faber-medium`
- **Pasta do motor:** pode deixar vazio.

Salve. A tela deve mostrar "Reconhecimento de voz pronto" e "Voz dos mobs pronta".

O mod detecta sozinho que é Whisper, usa a versão `int8` (mais rápida) e escolhe o idioma pelo
idioma do jogo (jogo em português → Whisper em português).

## 4. Usar

- Olhe para o mob (até 12 blocos), aperte **V**, fale e aperte **V** de novo para enviar.
  Ou segure **Ctrl+V** enquanto fala.
- O log mostra quanto tempo cada etapa levou.

## Dicas para PCs fracos

- Comece com `whisper-base`; se o reconhecimento demorar, troque para `whisper-tiny`.
- `voiceThreads` (Threads, em Ctrl+K): 2 é um bom padrão. Com 4 núcleos e o Ollama rodando, não passe de 2.
- Piper tem uma voz só por modelo. Para os mobs não soarem todos iguais, cada mob fala numa
  velocidade um pouco diferente (`ttsVaryPerMob` em `config/mobmind.json`; `false` desliga).
- Se o Whisper "ouvir" frases como "Legendas pela comunidade Amara.org" em silêncio, o mod descarta.
  São frases que o Whisper inventa com ruído; fale mais perto do microfone.
