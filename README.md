<div align="center">

<img src="assets/logo.png" alt="SkyHand" width="140">

# SHDisplayEnhanced

*Menu /deco des décorations : séries à compléter, fusion des doubles, paliers de collection et revente.*

<img src="https://img.shields.io/badge/Paper-26.3-f2a900?style=for-the-badge" alt="Paper 26.3"> <img src="https://img.shields.io/badge/Java-25-e76f00?style=for-the-badge" alt="Java 25"> <img src="https://img.shields.io/badge/SkyHand-Opale-3aa655?style=for-the-badge" alt="SkyHand Opale">

</div>

---

## Présentation

Menu `/deco` des décorations (objets de BlockDisplayCreator ou tout autre objet) :

- **Séries** : le joueur enregistre une décoration en la posant depuis son curseur sur sa case ; elle quitte son
  inventaire et rejoint sa collection. Une série terminée donne sa récompense.
- **Fusion des doubles** : des décorations d'un même rang, déjà enregistrées, donnent une décoration du rang au-dessus
  (5 ✯, 7 ✯✯ ou 9 ✯✯✯ par défaut, `fusion.nombre-par-rang`),
  tirée au hasard, qu'il l'ait déjà ou non (un doublon fait partie du jeu) ; le joueur fusionne autant qu'il veut
  (rang maximum réglable, séries d'événement exclues).
- **Paliers de collection** : une récompense à chaque nombre de décorations enregistrées, toutes séries confondues ;
  un palier atteint avant son ajout est donné à la connexion suivante, une seule fois.
- **Vente** : les doubles d'une décoration enregistrée se revendent au serveur (`shop.yml`), triés par série puis par
  rang, sur plusieurs pages.

Sécurité et confort : un double-clic ne compte qu'une fois (`gui.delai-entre-clics-ms`) ; une fusion à partir d'un
rang réglable et une vente à partir d'un rang réglable demandent un second clic ; une fusion est refusée quand
l'inventaire ne peut pas recevoir la décoration, et les doubles sont
rendus si la commande de remise ne donne rien. Un palier attend une permission réglable (par exemple celle donnée
après des heures de jeu) et assez de place dans l'inventaire. La case d'une décoration à enregistrer brille quand
le joueur la porte (un clic sans curseur l'enregistre en deux temps) et dit où elle s'obtient. Sons, titres à
l'écran et mots au singulier ou au pluriel se règlent dans `config.yml`.

Menus : tous ont le même cadre (vitres de contour sur le bord, vitres d'accent dans les colonnes 2 et 8, cases du
milieu vides), l'objet d'information en haut au milieu, le retour en bas à gauche et les flèches de page en bas. Les
séries, les décorations d'une série, la vente et les paliers se rangent par lignes centrées (`gui.par-ligne`) ; la
liste des séries et le menu d'une série prennent 5 ou 6 lignes pour que leur contenu tombe au milieu
(`gui.collection.disposition: fichier` garde à la place la case `slot` de chaque décoration). Chaque ouverture de menu
et changement de page joue `sons.ouverture`. Vitres, tailles, cases, textes et sons se règlent dans `config.yml`.

Une décoration est reconnue par l'identifiant que porte son objet (clé `objets.cle-identifiant`, valeur `bdc` dans
la série) : un objet dont le nom ou la description a changé depuis reste reconnu. Sans `bdc`, l'objet doit avoir
exactement le nom, la description, les enchantements et les flags de la série.

Utilisé sur : **Opale**.

## Dépendances

- Optionnelles : `PlaceholderAPI`, `Vault`, `SHNetwork` (plusieurs serveurs de jeu, voir plus bas)

## Commandes

| Commande | Alias | Description | Permission |
|---|---|---|---|
| `/deco` | `/decorations` | Ouvre le menu des décorations : séries, fusion, vente, paliers et collection du joueur. | — |
| `/shdisplayenhanced reload` | `/shdeco`, `/shdisplay` | Relit `config.yml`, `messages.yml`, `shop.yml` et `collections/*.yml`. Si un fichier est invalide, rien n'est rechargé et le fichier fautif est indiqué. La section `reseau` demande un redémarrage. | `shdisplayenhanced.admin.reload` |
| `/shdisplayenhanced import` | `/shdeco`, `/shdisplay` | Avec SHNetwork : copie `playerdata.db` dans la base du réseau, sans toucher aux décorations déjà présentes. | `shdisplayenhanced.admin.import` |
| `/shdisplayenhanced info <joueur>` | `/shdeco`, `/shdisplay` | Affiche la progression d'un joueur : décorations par série, séries terminées, paliers obtenus et, avec SHNetwork, récompense de série déjà donnée. | `shdisplayenhanced.admin.info` |

La console peut utiliser les sous-commandes d'administration.

## Plusieurs serveurs de jeu (SHNetwork)

Sans SHNetwork, ou avec `reseau.actif: false`, les décorations enregistrées et les paliers donnés (lignes `#palier.<n>`) sont dans `playerdata.db` (SQLite) de chaque serveur, écrits au moment où le joueur les obtient.

Avec SHNetwork, la base du réseau remplace `playerdata.db` :

- les décorations d'un joueur sont lues à son arrivée, une fois que le serveur de départ a fini ses écritures (`awaitSaved`) ; avant cela, aucune décoration ne peut être enregistrée dans le menu ;
- chaque décoration est écrite en base au moment où le joueur l'enregistre (`INSERT IGNORE`), plus à la déconnexion ; la sauvegarde de départ n'attend que les écritures en cours ;
- la récompense d'une série et celle d'un palier (`#palier.<n>`) sont réservées en base (`INSERT IGNORE` dans `displayenhanced_rewards`) : le serveur qui crée la ligne donne la récompense, l'autre ne donne rien. Si la base ne répond pas après trois essais, aucune récompense n'est donnée et la console l'indique ;
- `/shdisplayenhanced import` reprend `playerdata.db` dans la base ; il peut être relancé sans rien écraser.

Tables : `displayenhanced_items` (joueur, décoration, date) et `displayenhanced_rewards` (joueur, série, date), créées au démarrage si l'utilisateur a le droit CREATE (`sql/schema.sql` pour le faire à la main).

## Permissions

| Permission | Description | Par défaut |
|---|---|---|
| `shdisplayenhanced.admin` | Toutes les sous-commandes de `/shdisplayenhanced`. | `op` |
| `shdisplayenhanced.admin.reload` | `/shdisplayenhanced reload`. | `op` |
| `shdisplayenhanced.admin.import` | `/shdisplayenhanced import`. | `op` |
| `shdisplayenhanced.admin.info` | `/shdisplayenhanced info`. | `op` |

`/deco` n'a pas de permission : tous les joueurs l'utilisent.

## Configuration

Fichiers par défaut, avec des valeurs d'exemple. Cliquez sur un fichier pour l'ouvrir :

<pre>
plugins/SHDisplayEnhanced/
├── <a href="src/main/resources/config.yml">config.yml</a>
├── <a href="src/main/resources/messages.yml">messages.yml</a>
├── <a href="src/main/resources/shop.yml">shop.yml</a>
└── collections/
    └── <a href="src/main/resources/collections/ferme.yml">ferme.yml</a>
</pre>

Les sous-dossiers de `collections/` (par exemple `collections/evenements/noel_2026.yml`) servent seulement à ranger les fichiers : toutes les séries sont chargées toute l'année, et on peut enregistrer et revendre leurs décorations à tout moment.

Dans `gui.collection.sources`, `%doubles%` devient le nombre de doubles du rang en dessous qu'une fusion demande (`fusion.nombre-par-rang`).

## Compilation

Java 25 et Maven :

```bash
mvn clean package
```

Le jar est généré dans `target/`.

---

<div align="center">

<sub>Développé par <b>Cry_Legende</b> pour le serveur <b>SkyHand</b> · Tous droits réservés</sub>

</div>
