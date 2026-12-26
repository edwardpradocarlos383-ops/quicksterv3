# Quicksters (Fabric, Minecraft 26.3)

> Esta é a primeira versão e **ainda não foi compilada nem testada dentro do jogo**. Se algo falhar, mande o erro (log do build ou `latest.log`).

## Gerar o .jar

**Pelo GitHub (não precisa instalar nada)**
1. Crie um repositório e envie todo o conteúdo desta pasta, incluindo a pasta oculta `.github` (o GitHub Desktop envia tudo).
2. Abra a aba **Actions**, escolha a execução "build" e baixe **quicksters-jar**.

**No seu PC**: instale o JDK 25 e rode `gradlew build` (Windows) ou `./gradlew build`. O arquivo sai em `build/libs/`.

## Instalar
Fabric Loader 0.20.1+ e Fabric API para 26.3. Coloque o `.jar` do Quicksters na pasta `mods`. Em multiplayer, o servidor e todos os jogadores precisam do mod.

## Controles (mude em Opções > Controles > Quicksters - Poderes)
| Tecla | Poder | Como usar |
|---|---|---|
| R | Super velocidade | toque liga/desliga; segure + scroll muda o nível (0 a 10) |
| V | Vibração molecular | toque liga/desliga; segure + scroll muda o nível (0 a 4) |
| H | Quickmind | toque |
| J | Voltar no tempo | toque; corra para frente = volta, para trás = avança |

## Como funciona
- **Velocidade:** com a barra cheia, continuar correndo aumenta a velocidade até um teto (perto de 600 km/h). O impulso continua no ar. Correndo (sprint) você anda sobre a água. Segurando pulo encostado numa parede, você sobe. Quanto mais rápido, mais forte o soco. Barra cheia, parado, e saindo correndo: estrondo sônico que só empurra.
- **Vibração:** atravessa paredes, não dá para bater em nada, e só outro jogador vibrando (ou o void e /kill) causa dano em você. Quem você atravessa leva dano contínuo; um mob atravessado correndo morre na hora. Nível 4: quase invisível, sem ser detectado, quebra blocos e arremessa quem bate.
- **Quickmind:** o mundo roda a cerca de 3% da velocidade e mobs não causam dano. Com mais jogadores, todos apertam a própria tecla (30 s). Dura 3 minutos.
- **Voltar no tempo:** até 3 dias do Minecraft (60 minutos de jogo). Você fica parado: W volta, S avança, J para. Para os outros, você sai correndo e some.

## Limites da viagem no tempo
- Só volta ao que foi gravado desde que você entrou no mundo; ao sair, o histórico é apagado.
- Grava num raio de 64 blocos em volta dos jogadores.
- Blocos restaurados podem devolver algo que você já pegou, e redstone pode se comportar de forma estranha. Faça uma cópia do mundo antes.
- Muito tempo de histórico usa mais memória.
