# Guia Completo para Publicar no CurseForge — ChestButler

Arquivos já preparados na pasta do projeto:
- **Arquivo do Mod (`.jar` pronto para upload):** `build/libs/ChestButler-0.1.0.jar`
- **Ícone oficial (`512x512` PNG, sem texto, original):** `curseforge/chestbutler-icon.png`
- **Licença:** `LICENSE` (MIT)
- **README base:** `README.md`

---

## Passo 1: O que preencher em "Create Project" (Start a Project)

Acesse [authors.curseforge.com](https://authors.curseforge.com/) -> **Projects** -> **Create a Project** e escolha **Hytale**:

1. **Name (Nome do Projeto):**
   ```text
   ChestButler
   ```
   *(Regra do CurseForge: não coloque número de versão nem a palavra "Mod" no título.)*

2. **URL Slug (gerado automaticamente):**
   ```text
   chestbutler
   ```

3. **Project Type / Main Category (Tipo / Categoria Principal):**
   - Escolha **Mods** / **Server Plugins** (ou a categoria principal equivalente do Hytale no painel)
   - **Categories / Subcategories:** `Storage` (Armazenamento), `Utility & QoL` (Utilidade).

4. **Summary (Resumo curto — obrigatório em Inglês para aprovação da moderação, até 255 caracteres):**
   ```text
   All-in-one storage hub chest for Hytale: auto-sort or mix items across nearby chests, search & extract from your storage network, organize messy chests, and set per-chest category/item filters.
   ```

5. **Description (Descrição completa — obrigatório conter Inglês; abaixo já inclui Inglês + Português):**
   Copie e cole o bloco abaixo no editor de descrição do CurseForge:

   ````markdown
   # ChestButler — Smart Storage Hub & Auto-Sorter

   **ChestButler** adds a unified **Butler Chest** (Single 18-slot & Double 36-slot) that manages all plain chests within a **24-block radius** — no pipes or cables required!

   ## Features
   * **Craftable Butler Chest:** Craft at the Workbench (`1x Small Crude Chest + 3x Iron Bar + 3x Copper Bar`). Place two side-by-side to form a 36-slot Large Butler Chest with vanilla lid animations and 3D sounds.
   * **Store & Mix Mode (`Mix: ON / OFF`):** Stacks matching items first, groups by category, and with **Mix: ON** fills accessible chests to capacity before moving to the next — while strictly respecting your filtered and locked chests.
   * **Quick Deposit & Shortcuts:** Use **Deposit All** (with a **Hotbar: OFF / ON** toggle to keep your tools/weapons safe), double-click to move all matching items, right-click for single items, or `Shift + Left-Click + Drag` to sweep across slots.
   * **Network Extractor & Search:** Check remaining free slots at a glance, search items (accent-insensitive, multi-word), pull `1` or a full `Stack` from nearby chests, or click **Organize Chests** to tidy and stack your entire storage room.
   * **Per-Chest Filters (`Shift + F` on any chest):**
     * **Default (Type / Mix):** Groups by type or accepts overflow when Mix is ON.
     * **Filter: Same Type Only:** Dedicated category chest (e.g., Tools with Tools, Potions with Potions) — never mixed with other types!
     * **Filter: Existing Items:** Only accepts exact items already present in that chest.
     * **Blocked (Locked):** Completely ignored by ChestButler.
   * **Multiplayer & Localization:** Live UI sync across players, shared world settings, and built-in **English (`en-US`)** and **Portuguese (`pt-BR`)** translations.

   ## Installation
   Drop `ChestButler-0.1.0.jar` into your Hytale `UserData/Mods` folder (works in Singleplayer and Dedicated Servers; includes the Asset Pack automatically).

   ## Credits & Inspiration
   Inspired by the original [ChestButler](https://github.com/EladKarni/ChestButler) mod by **EladKarni**, rebuilt from the ground up for Hytale.

   ---

   ## 🇧🇷 Português (PT-BR)
   **ChestButler** adiciona o **Baú Mordomo** (Simples de 18 slots e Duplo de 36 slots), conectando automaticamente todos os baús comuns num raio de **24 blocos**:
   * **Guardar Inteligente + `Misturar: ON / OFF`:** Empilha itens iguais, separa por tipo e preenche os baús livres respeitando filtros e bloqueios.
   * **Enviar Tudo + `Barra Rápida: OFF / ON`:** Envie toda a mochila para o depósito com um clique (com opção de incluir ou proteger a hotbar) e atalhos completos (duplo clique, botão direito e `Shift + Clique Esquerdo + Arrastar`).
   * **Extrator da Rede e Busca:** Veja os slots livres restantes, pesquise sem depender de acentos, puxe `1` ou `Pilha` e clique em **Organizar Baús** para arrumar toda a sala de baús.
   * **Filtros por Baú (`Shift + F` mirando no baú):** *Padrão (Tipo / Mistura)*, *Filtro: Só Mesmo Tipo* (ex.: ferramentas com ferramentas, poções com poções), *Filtro: Itens do Baú* e *Bloqueado*.
   ````

6. **Avatar / Icon (Ícone do Projeto):**
   - Selecione o arquivo: `curseforge/chestbutler-icon.png` (`512x512` PNG).

7. **License (Licença):**
   - Selecione **MIT License** (já deixei o arquivo `LICENSE` criado na raiz do projeto). *(Se não quiser código aberto, escolha **All Rights Reserved**.)*

8. Clique em **Create**!

---

## Passo 2: Enviar o Arquivo do Mod (Upload File)

Assim que a página do projeto abrir no painel de autor (ela ainda ficará como *Draft / Under Review* até você subir um arquivo!):

1. Vá na aba **Files** -> clique em **Upload File**.
2. **File:** selecione:
   ```text
   build/libs/ChestButler-0.1.0.jar
   ```
   *(Importante: envie apenas o `.jar`, nunca o `.zip` antigo).*
3. **Display Name (Nome de exibição do arquivo):**
   ```text
   ChestButler v0.1.0
   ```
4. **Release Type (Tipo de lançamento):**
   - Escolha **Release** (recomendado para aparecer como download principal no aplicativo do CurseForge) ou **Beta**.
5. **Changelog (Notas da versão):**
   ```markdown
   Initial release (v0.1.0):
   - Added craftable Butler Chest (18 slots) & Large Butler Chest (36 slots).
   - Added auto-store with Mix ON/OFF toggle and persistent space warnings.
   - Added Deposit All with Hotbar ON/OFF toggle, double-click, and Shift+Drag sweep.
   - Added Network Extractor with free-slot counter, search, and Organize Chests.
   - Added per-chest filters via Shift+F (Default, Same Type Only, Existing Items, Blocked).
   - Added full multiplayer sync and EN-US / PT-BR translations.
   ```
6. **Supported Game Versions / Environment:**
   - Marque a versão atual do **Hytale** disponível na lista (`0.7.x` / versão atual listada pelo CurseForge).
   - Se pedir **Environment**, marque **Server** e **Client** (pois inclui o Asset Pack embutido para Singleplayer e Multiplayer).
7. Clique em **Submit File**.

---

## Passo 3: Imagens e Aprovação da Moderação (Dicas Importantes)

1. **Aba Images (Galeria) — Altamente Recomendado:**
   - Suba 2 ou 3 prints in-game na aba **Images** (por exemplo: a interface completa do *Baú Mordomo + Extrator da Rede* e o menu *Filtro do Baú* do `Shift + F`). Projetos com screenshots aprovam mais rápido e atraem muito mais downloads.
2. **Links Opcionais (Settings -> Links):**
   - Se subir o repositório no GitHub depois, adicione os links de **Source** e **Issues**.
3. **Revisão da Moderação do CurseForge:**
   - Depois de enviar o primeiro arquivo `.jar` e preencher a descrição em inglês, o projeto entra automaticamente na fila **Under Review** dos moderadores do CurseForge (normalmente leva de algumas horas a 1–2 dias úteis na primeira publicação; atualizações futuras costumam aprovar em minutos).
