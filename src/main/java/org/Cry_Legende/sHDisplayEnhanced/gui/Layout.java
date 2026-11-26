package org.Cry_Legende.sHDisplayEnhanced.gui;

import java.util.ArrayList;
import java.util.List;

/**
 * Disposition des menus. Le bord (ligne du haut, ligne du bas, première et dernière colonne) porte les vitres de
 * contour, les colonnes 2 et 8 les vitres d'accent, et le contenu se range entre les deux : par lignes de
 * gui.par-ligne objets au plus, lignes équilibrées (les plus pleines en haut), chaque ligne centrée, le bloc centré en
 * hauteur.
 */
public final class Layout {

    private Layout() {
    }

    /** Lignes de contenu d'un menu de cette taille, sans la ligne du haut ni celle du bas. */
    public static int contentRows(int size) {
        return Math.max(1, size / 9 - 2);
    }

    public static int rowsFor(int count, int perRow) {
        return Math.max(1, (count + perRow - 1) / perRow);
    }

    public static int perRow(int configured) {
        return Math.max(1, Math.min(7, configured));
    }

    /**
     * Taille d'un menu qui montre tout son contenu au milieu : 5 lignes pour 1 ou 3 lignes de contenu, 6 pour 2 ou 4.
     * Au-delà, 6 lignes et 7 objets par ligne.
     */
    public static int centredSize(int count, int perRow) {
        int rows = rowsFor(count, perRow(perRow));
        return rows % 2 == 1 && rows <= 3 ? 45 : 54;
    }

    /** Objets d'une page dans un menu de cette taille. */
    public static int capacity(int size, int perRow) {
        return contentRows(size) * perRow(perRow);
    }

    /**
     * Cases de count objets dans un menu de cette taille. S'ils ne tiennent pas en lignes de perRow, les lignes passent à
     * 7 objets (colonnes d'accent comprises) ; ce qui ne tient toujours pas n'a pas de case.
     */
    public static List<Integer> centred(int count, int size, int perRow) {
        int available = contentRows(size);
        int width = perRow(perRow);
        int rows = rowsFor(count, width);
        if (rows > available) {
            width = 7;
            rows = rowsFor(count, width);
        }
        rows = Math.min(rows, available);
        int first = 1 + (available - rows) / 2;
        List<Integer> cells = new ArrayList<>();
        int left = Math.min(count, rows * width);
        for (int r = 0; r < rows && left > 0; r++) {
            int inRow = Math.min(width, (left + rows - r - 1) / (rows - r));
            for (int column : columns(inRow)) {
                cells.add((first + r) * 9 + column);
            }
            left -= inRow;
        }
        return cells;
    }

    /**
     * Colonnes d'une ligne de k objets (7 au plus) : un nombre impair fait un bloc autour de la colonne du milieu, un
     * nombre pair deux moitiés de part et d'autre de la colonne du milieu, laissée vide (4 objets : 3, 4, 6, 7).
     */
    static int[] columns(int k) {
        k = Math.max(0, Math.min(7, k));
        int[] columns = new int[k];
        int half = k / 2;
        if (k % 2 == 1) {
            for (int i = 0; i < k; i++) columns[i] = 4 - half + i;
        } else {
            for (int i = 0; i < half; i++) {
                columns[i] = 4 - half + i;
                columns[half + i] = 5 + i;
            }
        }
        return columns;
    }

    /** Case de la dernière ligne à cette colonne (1 à 9). */
    public static int bottom(int size, int column) {
        return size - 9 + Math.max(1, Math.min(9, column)) - 1;
    }

    /**
     * Cases de n boutons sur la ligne du milieu, une case vide entre deux (3 boutons dans 5 lignes : 20, 22, 24) ;
     * au-delà de 4, côte à côte.
     */
    public static List<Integer> spaced(int n, int size) {
        int middle = (size / 9) / 2 * 9 + 4;
        List<Integer> cells = new ArrayList<>();
        if (n <= 4) {
            for (int i = 0; i < n; i++) cells.add(middle - (n - 1) + 2 * i);
            return cells;
        }
        for (int column : columns(n)) cells.add(middle - 4 + column);
        return cells;
    }

    public static boolean isBorder(int slot, int size) {
        int column = slot % 9;
        return slot < 9 || slot >= size - 9 || column == 0 || column == 8;
    }

    public static boolean isAccent(int slot, int size) {
        int column = slot % 9;
        return !isBorder(slot, size) && (column == 1 || column == 7);
    }
}
