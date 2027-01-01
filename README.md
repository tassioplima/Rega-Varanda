# Rega Varanda 🪴

App Android (Kotlin + Jetpack Compose) para ajudar a cuidar das plantas da varanda:
ele estima quanto sol a varanda recebe com base na sua localização e na orientação
da fachada, calcula a frequência de rega ideal para cada planta considerando o
clima do dia, e dá dicas diárias de cuidado.

## Telas

<table>
  <tr>
    <td width="33%" align="center" valign="top">
      <img src="docs/images/inicio.png" width="240" alt="Início: O que regar agora, o clima de hoje e dos próximos dias. Um toque registra a rega."><br>
      <b>Início</b><br>O que regar agora, o clima de hoje e dos próximos dias. Um toque registra a rega.
    </td>
    <td width="33%" align="center" valign="top">
      <img src="docs/images/planta.png" width="240" alt="Cada planta: Intervalo de rega e as regas das últimas duas semanas."><br>
      <b>Cada planta</b><br>Intervalo de rega e as regas das últimas duas semanas.
    </td>
    <td width="33%" align="center" valign="top">
      <img src="docs/images/sol.png" width="240" alt="Lugar e sol: Horas de sol hoje e em cada mês, e qual lugar combina mais com a planta."><br>
      <b>Lugar e sol</b><br>Horas de sol hoje e em cada mês, e qual lugar combina mais com a planta.
    </td>
  </tr>
  <tr>
    <td width="33%" align="center" valign="top">
      <img src="docs/images/fotos.png" width="240" alt="Fotos com IA: Histórico de fotos, antes e depois, diagnóstico e dicas."><br>
      <b>Fotos com IA</b><br>Histórico de fotos, antes e depois, diagnóstico e dicas.
    </td>
    <td width="33%" align="center" valign="top">
      <img src="docs/images/saude.png" width="240" alt="Saúde: Estado e tendência de todas as plantas."><br>
      <b>Saúde</b><br>Estado e tendência de todas as plantas.
    </td>
    <td width="33%" align="center" valign="top">
      <img src="docs/images/lugares.png" width="240" alt="Lugares e lembretes: Área interna ou externa, direção de cada lugar e horários dos avisos."><br>
      <b>Lugares e lembretes</b><br>Área interna ou externa, direção de cada lugar e horários dos avisos.
    </td>
  </tr>
  <tr>
    <td width="33%" align="center" valign="top">
      <img src="docs/images/viagem.png" width="240" alt="Modo viagem: Lista de regas por dia para enviar a quem vai cuidar das plantas."><br>
      <b>Modo viagem</b><br>Lista de regas por dia para enviar a quem vai cuidar das plantas.
    </td>
    <td width="33%" align="center" valign="top">
      <img src="docs/images/backup.png" width="240" alt="IA e backup: Claude ou Gemini para as fotos, e backup manual ou automático."><br>
      <b>IA e backup</b><br>Claude ou Gemini para as fotos, e backup manual ou automático.
    </td>
    <td width="33%" align="center" valign="top">
      <img src="docs/images/escuro.png" width="240" alt="Tema escuro: Claro, escuro ou igual ao do celular."><br>
      <b>Tema escuro</b><br>Claro, escuro ou igual ao do celular.
    </td>
  </tr>
  <tr>
    <td width="33%" align="center" valign="top">
      <img src="docs/images/ajustes.png" width="240" alt="Ajustes: Direção da varanda, com bússola, e o que tapa o sol."><br>
      <b>Ajustes</b><br>Direção da varanda, com bússola, e o que tapa o sol.
    </td>
    <td width="33%" align="center" valign="top">
      <img src="docs/images/widget.png" width="240" alt="Widget: As plantas que precisam de água, na tela inicial do celular."><br>
      <b>Widget</b><br>As plantas que precisam de água, na tela inicial do celular.
    </td>
    <td width="33%" align="center" valign="top">
      <img src="docs/images/tema.gif" width="240" alt="Botão de dia e noite: O sol desliza e vira lua."><br>
      <b>Botão de dia e noite</b><br>O sol desliza e vira lua.
    </td>
  </tr>
</table>

Os prints usam plantas e clima de exemplo.

## Como funciona

1. **Localização e clima**: o app pede permissão de localização e usa a API pública
   e gratuita [Open-Meteo](https://open-meteo.com) (sem necessidade de API key) para
   buscar temperatura máxima/mínima, índice UV, chance de chuva e a duração real de
   sol (já descontando nuvens) do dia.
2. **Sol de cada lugar**: em *Ajustes* você diz para onde a varanda principal está virada e,
   ali ou na tela de cada planta, cadastra outros lugares (varanda de trás, sala...), cada um com sua direção, se é área
   interna ou externa e se há prédio em frente ou cobertura em cima. O app calcula a posição
   do sol ao longo do dia e do ano para saber quantas horas de sol direto chegam ali. Se você
   já mediu as horas da varanda principal, pode informá-las.
3. **Plantas**: cada planta tem uma categoria (cacto/suculenta, hortaliça, ervas, flor
   ornamental, folhagem tropical, outra) com uma frequência de rega e necessidade de
   adubação padrão, que você pode sobrescrever.
4. **Cálculo de rega**: combinando o sol estimado com a temperatura e chance de chuva
   do dia, o app decide se a planta precisa de rega 1x, 2x (dias muito quentes e
   ensolarados) ou se pode esticar o intervalo (previsão de chuva). Plantas marcadas como
   "Pega chuva" contam a chuva de verdade como rega e, no dia da rega, esperam se vier
   chuva forte amanhã. A leitura do medidor de umidade também vale: terra úmida adia a
   rega e terra seca adianta. Sem previsão (sem rede ou
   localização), vale o intervalo-base de cada planta.
5. **Dicas diárias**: um card com recomendações do dia (calor extremo, UV alto, geada ou
   calor forte nos próximos dias,
   necessidade de adubação, dica de cuidado da planta).
6. **Lembretes**: notificações automáticas (via WorkManager) checam 2x por dia
   se alguma planta está precisando de rega, nos horários escolhidos em Ajustes (7h e 18h
   por padrão). O botão "Reguei" da notificação registra a rega sem abrir o app.
7. **Fotos e evolução**: na tela de cada planta você tira fotos (câmera do celular)
   que ficam guardadas num histórico. Cada foto é analisada pela IA de visão escolhida
   (Anthropic Claude ou Google Gemini), que sugere um estado de saúde (Saudável/
   Atenção/Crítica) e dá diagnóstico + dicas específicas de rega, poda, vitaminas/
   adubação e troca de vaso. Você confirma ou corrige o estado sugerido.
8. **Dashboard de saúde**: a aba Saúde, com o resumo de todas
   as plantas — estado atual, miniatura da última foto e tendência (melhorando/
   piorando/estável) com base no histórico de avaliações.
9. **Bússola embutida**: em Configurações (ou ao editar uma planta com local próprio)
   há um botão "Usar bússola" que lê o magnetômetro do celular em tempo real e já
   seleciona a direção mais próxima automaticamente — não depende de nenhum app de
   bússola externo (o Android não vem com um por padrão).
10. **Lugar e sol da planta**: a tela da planta mostra o sol de hoje e de cada mês, se o lugar
    combina com ela nesta época e permite trocá-la de lugar com um toque. Uma planta virada
    para um lado diferente do resto do lugar pode ter a própria direção.
11. **Lugares**: cada planta pode ter um lugar (Varanda, Sala, Quintal...). O Início filtra
    por lugar e registra a rega de todas as que estão na lista com um toque.
12. **Modo viagem**: escolha as datas e envie a lista de regas, dia a dia, para quem vai
    cuidar das plantas.
13. **Widget**: mostra na tela inicial do celular o que precisa de água, com um botão de
    rega por planta.
14. **Backup automático**: uma vez por semana, numa pasta à sua escolha, guardando os
    4 mais recentes. Também dá para exportar e importar à mão.
15. **Tema**: botão de dia e noite no alto de Ajustes, ou igual ao tema do celular.

## Configurando a análise de fotos por IA

Na aba Ajustes, escolha o provedor (Anthropic ou Google Gemini) e cole a
chave da API correspondente:
- Anthropic: gerada em console.anthropic.com
- Google Gemini: gerada em aistudio.google.com/apikey

Cada chave é guardada separadamente e de forma criptografada (EncryptedSharedPreferences)
só no aparelho, e usada apenas para chamar a API do provedor escolhido diretamente do
celular — nunca passa por nenhum servidor intermediário. Sem chave configurada, as
fotos continuam sendo guardadas normalmente, só a análise de IA fica pendente.

## Stack técnica

- Kotlin + Jetpack Compose (Material 3), navegação sem animação de transição
- Navigation Compose
- Room (persistência das plantas e fotos)
- DataStore Preferences (configuração da varanda) + EncryptedSharedPreferences (chave de API)
- OkHttp + org.json (cliente HTTP simples para Open-Meteo e para a API da Anthropic)
- Coil (carregamento das fotos das plantas)
- WorkManager (lembretes periódicos)
- `android.location.LocationManager` puro (sem depender do Google Play Services)
- Captura de fotos via `ActivityResultContracts.TakePicture()` + FileProvider (sem CameraX)
- Bússola via sensor `TYPE_ROTATION_VECTOR` (`SensorManager`), sem app externo

## Como abrir e rodar

1. Abra a pasta `RegaVaranda` no Android Studio (versão recente, com JDK 17+).
2. Deixe o Gradle sincronizar (usa Gradle 8.13 + AGP 8.9.1 + Kotlin 2.1.0).
3. Rode em um emulador ou celular com Android 8.0 (API 26) ou superior.

Ou via linha de comando:

```bash
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

> Este projeto já foi validado com builds reais (`assembleDebug`) e instalado/testado
> em um dispositivo Android físico durante o desenvolvimento, incluindo captura de
> foto pela câmera real, leitura real do sensor de bússola e navegação entre todas
> as telas.

## Publicar uma versão

Publicar uma release no GitHub gera o APK assinado e anexa nela. O workflow precisa de dois
secrets em *Settings > Secrets and variables > Actions*:

- `SIGNING_KEYSTORE_BASE64`: o arquivo da chave (alias `regavaranda`) em base64.
- `SIGNING_PASSWORD`: a senha da chave.

Guarde uma cópia da chave: sem ela, não dá mais para atualizar o app já instalado.

## Fontes

Bricolage Grotesque (títulos) e Figtree (texto), ambas sob a SIL Open Font License; as
licenças estão em `licenses/`.
