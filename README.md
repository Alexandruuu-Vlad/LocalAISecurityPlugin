# Local AI Security Analyzer

Plugin pentru IntelliJ IDEA care combină analiza statică rapidă cu modele LLM rulate local prin **Ollama**, pentru detectarea și remedierea vulnerabilităților de securitate direct în editor.

Întreaga analiză rulează 100% local pe mașina dezvoltatorului (`http://localhost:11434`), fără ca sursele proiectului să fie trimise către servere externe sau API-uri cloud.

---

## Cuprins
1. [Cerințe de sistem](#cerințe-de-sistem)
2. [Pregătirea serverului Ollama](#pregătirea-serverului-ollama)
3. [Instalarea plugin-ului](#instalarea-plugin-ului)
4. [Configurare în IntelliJ IDEA](#configurare-în-intellij-idea)
5. [Ghid de utilizare pas cu pas](#ghid-de-utilizare-pas-cu-pas)
6. [Vulnerabilități detectate și limbaje suportate](#vulnerabilități-detectate-și-limbaje-suportate)
7. [Arhitectura și structura codului](#arhitectura-și-structura-codului)
8. [Probleme frecvente (Troubleshooting)](#probleme-frecvente-troubleshooting)

---

## Cerințe de sistem

### Hardware recomandat
- **Procesor / Arhitectură:** Apple Silicon (M1 / M2 / M3 / M4) sau procesor x86_64 cu suport AVX2 (sau placă video dedicată NVIDIA/AMD pentru inferență rapidă).
- **Memorie RAM:**
  - Minim **8 GB RAM** (pentru modele compacte de `1.5B – 3B` parametri, ex. `qwen2.5-coder:1.5b` sau `llama3.2:3b`).
  - Recomandat **16 GB RAM** sau mai mult (pentru modele de `7B – 8B` parametri, ex. `qwen2.5-coder:7b` sau `deepseek-coder:6.7b`).
- **Spațiu pe disc:** ~5 GB liberi pentru serverul Ollama și fișierele modelului local.

### Software necesar
- **Sistem de operare:** macOS 12+, Windows 10/11 sau Linux (Ubuntu 20.04+).
- **IDE:** IntelliJ IDEA (Community Edition sau Ultimate) versiunea **2023.2** sau mai nouă.
- **Ollama:** versiunea **0.1.30** sau mai nouă.
- **Java Development Kit (JDK):** **JDK 17** sau **JDK 21** (necesar doar dacă dorești să compilezi plugin-ul din surse cu Gradle; nu este necesar pentru instalarea arhivei `.zip`).

---

## Pregătirea serverului Ollama

Plugin-ul are nevoie de serverul local Ollama pornit în fundal pentru funcțiile de analiză profundă, refactoring și verificare la commit.

1. **Instalează Ollama:**
   - **macOS / Windows:** Descarcă și instalează aplicația de pe [ollama.com](https://ollama.com).
   - **Linux:**
     ```bash
     curl -fsSL [https://ollama.com/install.sh](https://ollama.com/install.sh) | sh
     ```

2. **Descarcă un model optimizat pentru cod:**
   Deschide un terminal și rulează:
   ```bash
   ollama pull qwen2.5-coder:7b
   ```
   *(Dacă ai un sistem cu 8 GB RAM și vrei timpi de răspuns mai mici, poți folosi varianta mai ușoară: `ollama pull qwen2.5-coder:1.5b`.)*

3. **Verifică dacă serverul răspunde:**
   ```bash
   curl http://localhost:11434/api/tags
   ```
   Dacă primești un răspuns JSON cu lista modelelor descărcate, serverul este pregătit.

---

## Instalarea plugin-ului

### Varianta 1: Instalare din arhiva `.zip` (Recomandat)
1. Mergi la pagina de **[Releases](https://github.com/Alexandruuu-Vlad/LocalAISecurityPlugin/releases/tag/v1.0.0)** și descarcă fișierul **`LocalAiSecurityPlugin-1.0.0.zip`**.
2. Deschide IntelliJ IDEA.
3. Intră în **Settings / Preferences** (`Cmd + ,` pe macOS sau `Ctrl + Alt + S` pe Windows/Linux) -> **Plugins**.
4. Apasă pe iconița **rotiță dințată** din partea de sus -> **Install Plugin from Disk...**.
5. Selectează arhiva `.zip` descărcată, apasă **OK** și repornește IntelliJ IDEA când ți se solicită.

### Varianta 2: Compilare și rulare din codul sursă (Gradle)
Dacă vrei să modifici codul sursă sau să rulezi o instanță sandbox separată:
```bash
git clone [https://github.com/Alexandruuu-Vlad/LocalAISecurityPlugin.git](https://github.com/Alexandruuu-Vlad/LocalAISecurityPlugin.git)
cd LocalAISecurityPlugin

# Pornire instanță sandbox IntelliJ IDEA cu plugin-ul încărcat (folosind JDK 21 sau 17)
JAVA_HOME=$(/usr/libexec/java_home -v 21) ./gradlew runIde
```

Pentru a împacheta propria arhivă distribuibilă `.zip`:
```bash
JAVA_HOME=$(/usr/libexec/java_home -v 21) ./gradlew buildPlugin
```
Arhiva va fi salvată în directorul `build/distributions/`.

---

## Configurare în IntelliJ IDEA

1. Deschide **Settings / Preferences** -> **Tools** -> **Local AI Security**.
2. Verifică câmpul **Ollama Server URL** (implicit este `http://localhost:11434`).
3. Apasă butonul **Test Connection**. Dacă serverul este activ, vei primi confirmarea conexiunii, iar lista **Model** se va popula automat cu modelele instalate pe sistemul tău.
4. Selectează modelul dorit (ex. `qwen2.5-coder:7b`) și apasă **Apply** / **OK**.

---

## Ghid de utilizare pas cu pas

### 1. Inspecții live în editor (`0 ms` latență)
Imediat ce deschizi un fișier sursă, plugin-ul rulează verificările statice în fundal fără a apela modelul AI:
- Liniile care conțin tipare vulnerabile sunt subliniate cu **galben** în editor.
- Funcțiile deja securizate (ex. interogări parametrizate cu `PreparedStatement` sau execuție fără shell) nu generează alarme false.

### 2. Remediere automată pe funcție (`Alt + Enter`)
1. Plasează cursorul pe o linie subliniată cu galben.
2. Apasă **`Alt + Enter`** (sau click pe becul galben din marginea stângă) și alege **Remediază funcția cu Local AI (Ollama)**.
3. Plugin-ul extrage automat întreaga funcție/metodă din jurul liniei respective și o trimite către modelul local.
4. După câteva secunde, panoul **Security AI** din partea de jos a ecranului afișează explicația vulnerabilității, severitatea (`CRITICAL`, `HIGH`, `MEDIUM`, `LOW`) și codul rescris.

### 3. Previzualizare Diff și Aplicare Directă
- În editor, liniile exacte care urmează să fie înlocuite sunt evidențiate cu **roșu**.
- În panoul **Security AI** ai două opțiuni:
  - **Previzualizează Diff:** deschide comparatorul nativ side-by-side din IntelliJ IDEA, unde poți inspecta fiecare linie modificată înainte de a accepta.
  - **Aplică Direct:** înlocuiește automat codul în editor și curăță evidențierea roșie. Orice aplicare poate fi anulată imediat cu **`Cmd + Z`** (macOS) sau **`Ctrl + Z`** (Windows/Linux).

### 4. Scanare manuală pe selecție sau pe întreg folderul
- **Pe un fișier sau o bucată de cod:** Selectează codul dorit (sau lasă nimic selectat pentru tot fișierul), click dreapta -> **Scan for Security Vulnerabilities (Local AI)** (sau scurtătura `Ctrl + Alt + S`).
- **Audit pe un director întreg:** Click dreapta pe orice folder din panoul **Project** -> **Scan Folder for Security Vulnerabilities (Local AI)**.
- **Istoric și Export:** Din bara de sus a panoului **Security AI** poți naviga între toate scanările efectuate în sesiunea curentă și poți salva raportul pe disc prin butonul **Exportă Raport** (în format `.html` sau `.md`).

### 5. Pre-Commit Security Gate (Protecție Git)
1. Modifică un fișier introducând o vulnerabilitate gravă (ex. o parolă hardcodată sau o interogare SQL concatenată) și deschide fereastra de commit (**`Cmd + K`** / **`Ctrl + K`**).
2. Bifează fișierul și apasă **Commit**.
3. Plugin-ul interceptează commit-ul, verifică fișierele modificate și **blochează trimiterea** dacă detectează probleme de nivel `CRITICAL` sau `HIGH`, afișând lista exactă a riscurilor descoperite.

---

## Vulnerabilități detectate și limbaje suportate

- **Limbaje suportate:** Java, Python, C#, C, C++, JavaScript, TypeScript, Go, PHP, Ruby.
- **Categorii principale de vulnerabilități:**
  - SQL Injection (concatenare dinamică de interogări SQL)
  - OS Command Injection (`Runtime.exec`, `os.system`, `subprocess` cu `shell=True`, `Process.Start`)
  - Hardcoded Secrets (parole, chei API, token-uri, secrete JWT în codul sursă)
  - Path Traversal (construirea căilor de fișiere din input nevalidat)
  - Criptografie slabă (`MD5`, `SHA-1`, `DES`, generatoare pseudo-aleatoare nesigure)
  - Deserializare nesigură (`ObjectInputStream`, `pickle.loads`, `BinaryFormatter`)
  - Erori de memorie în C/C++ (`strcpy`, `sprintf`, `gets`)

---

## Arhitectura și structura codului

```text
src/main/java/...
├── OllamaService.java                 # Client HTTP pentru Ollama (/api/tags, /api/generate), parsare JSON strictă, mod Full Refactor vs. Fast-Gate
├── SecurityInspection.java            # Analizor static live în editor (0 ms latență, fără apeluri LLM)
├── SecurityQuickFix.java              # Extragere context funcție/metodă și declanșare remediere la Alt + Enter
├── ScanSecurityAction.java            # Scanare manuală pe fișier complet sau selecție de cod
├── ScanFolderSecurityAction.java      # Traversare recursivă a directoarelor din Project View și raport agregat
├── SecurityToolWindowFactory.java     # Panoul "Security AI" (badge-uri severitate, istoric scanări, Diff, aplicare 1-Click, export HTML/MD)
├── SecurityCheckinHandlerFactory.java # Integrare în pipeline-ul VCS Git Checkin pentru blocarea commit-urilor vulnerabile
└── SecuritySettingsConfigurable.java  # Pagina de setări (Settings > Tools > Local AI Security) cu testare conexiune și selecție model
```

---

## Probleme frecvente (Troubleshooting)

- **Butonul „Test Connection” afișează eroare de conexiune:**
  Verifică dacă aplicația Ollama rulează în bara de sus (macOS) / System Tray (Windows) sau pornește serverul manual din terminal cu comanda `ollama serve`.
- **Lista de modele din setări este goală:**
  Nu ai niciun model descărcat local. Rulează `ollama pull qwen2.5-coder:7b` în terminal, apoi apasă din nou **Test Connection** în IntelliJ IDEA.
- **Eroare Gradle la rularea `./gradlew buildPlugin` pe sisteme cu JDK 25/26:**
  Gradle 8.8 necesită JDK 17 sau JDK 21. Specifică explicit versiunea Java la rulare:
  ```bash
  JAVA_HOME=$(/usr/libexec/java_home -v 21) ./gradlew buildPlugin
  ```
- **Analiza durează prea mult pe o funcție mare:**
  Comută în setările plugin-ului pe un model mai compact (ex. `qwen2.5-coder:1.5b` sau `qwen2.5-coder:3b`) sau selectează strict metoda vizată înainte de scanare.

---

## Licență

Proiect dezvoltat în cadrul disciplinei *Medii și Instrumente de Programare* (Universitatea Transilvania din Brașov). Distribuit sub licență MIT.
