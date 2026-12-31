# VideoForge Studio Ultimate

Editor de vídeo Android com interface híbrida (HTML/CSS/JavaScript + Android nativo).

## Regras permanentes
- **Sem inteligência artificial:** não integrar IA generativa, modelos, efeitos inteligentes, serviços de IA ou dependências de IA.
- O processamento de media deve acontecer localmente no dispositivo.
- Compatibilidade mínima planeada: Android 11 (API 30).
- A interface e os recursos essenciais são empacotados no APK; não dependem de fontes remotas.
- A publicidade é opcional e nunca deve interromper edição, pré-visualização ou exportação.
- Não guardar credenciais, tokens ou segredos no repositório.

## Publicidade (fase de integração/teste)
- Google Mobile Ads SDK e UMP estão integrados no módulo Android.
- São usados apenas IDs de demonstração oficiais da Google durante o desenvolvimento.
- Foi adicionado um banner adaptável ancorado no rodapé, separado do WebView para não cobrir os controlos; o banner e o anúncio recompensado usam IDs oficiais de teste e podem gerar receita por impressões e cliques legítimos quando forem substituídos por unidades reais e aprovadas.
- Regra de monetização: a exportação gratuita aplica a marca de água VideoForge; a opção sem marca de água exige um anúncio recompensado concluído e validado pelo callback nativo do Google Mobile Ads SDK.
- A unidade recompensada ainda usa o ID oficial de teste da Google. Substituir pelo ID real da unidade antes da publicação.
- Se o anúncio não estiver disponível, falhar ou não for concluído, a opção sem marca de água não é desbloqueada. A exportação gratuita com marca de água continua disponível.
- A publicidade não aparece na timeline nem durante a edição. Não empilhar um intersticial logo depois do anúncio recompensado.
- Antes de produção, criar a aplicação e blocos de anúncios na conta AdMob, substituir o App ID e os blocos de teste pelos IDs reais, configurar mensagens de privacidade/consentimento e testar a política.
- Nunca clicar nos anúncios de teste ou produção para gerar receita artificial.

## Estado verificado
- Interface web inicial com temas Obsidian Dark e Pearl Light.
- Importação de vídeo através do seletor Android.
- Pré-visualização HTML5 local.
- Projeto Android/WebView configurado.
- GitHub Actions já compilou um APK de depuração em execução anterior.

## Ainda em desenvolvimento
- A timeline regista cortes e divisões; a exportação cria uma composição sequencial dos segmentos e aplica a velocidade selecionada.
- Motor de renderização local baseado em AndroidX Media3 Transformer: MP4, corte por intervalo e overlay de marca de água VideoForge na exportação gratuita.
- A exportação sem marca de água é desbloqueada apenas após a recompensa do anúncio e usa o mesmo renderizador sem overlay.
- O exportador guarda o MP4 através do seletor de documentos Android. Compatibilidade e desempenho ainda precisam de testes físicos no Itel A58 Pro.
- Biblioteca local de múltiplos projetos: criar, guardar automaticamente, abrir, renomear, eliminar e recuperar o projeto mais recente; cada projeto guarda URI de vídeo, cortes, divisões, velocidade, volume e texto de sobreposição.
- Ecrã inicial/biblioteca separado do editor, onde poderá existir um banner discreto.
- Testes de reprodução e desempenho em dispositivos Android físicos.

## Motor de exportação
- AndroidX Media3 Transformer 1.11.1 executa o processamento local e produz MP4.
- A exportação respeita os intervalos de corte e as divisões da timeline, aplicando a velocidade escolhida.
- O último projeto é guardado localmente com a referência persistente ao vídeo de origem e recuperado ao abrir novamente a aplicação.
- A modalidade gratuita aplica texto VideoForge diretamente aos frames; a modalidade sem marca de água só pode ser iniciada após confirmação do anúncio recompensado.
- O ficheiro temporário é criado na cache privada e copiado para o destino escolhido pelo utilizador através do seletor Android, sem bloquear a interface durante a cópia.
- Texto sobreposto editável já pode ser pré-visualizado e incluído na exportação local; estilos avançados, temporização por intervalo e múltiplas camadas ainda não estão implementados.
- Faixas de áudio independentes, mistura de várias fontes, transições e efeitos adicionais ainda não estão implementados no renderizador.

## Compilar
O workflow `.github/workflows/build-apk.yml` compila o APK de depuração e publica-o como artefacto do GitHub Actions. O APK de depuração não é uma versão de lançamento assinada para distribuição na Play Store.


### Exportação e projetos
- Os pontos de divisão são exportados como segmentos sequenciais com Media3 Composition.
- A velocidade selecionada é aplicada no processamento de cada segmento.
- O último projeto é guardado automaticamente localmente após alterações e recuperado ao reabrir a aplicação.


## Biblioteca de projetos e texto
- A biblioteca guarda vários projetos em ficheiros JSON na área privada da aplicação.
- Cada projeto pode ser aberto, renomeado ou eliminado; a ordenação usa a data de atualização.
- O texto personalizado é guardado no projeto, apresentado na pré-visualização e renderizado no MP4 pela Media3.
- A marca de água VideoForge permanece independente do texto personalizado e continua a ser aplicada à exportação gratuita.
- A biblioteca e o texto ainda precisam de validação funcional no dispositivo físico, reservada para o APK final conforme o plano.
