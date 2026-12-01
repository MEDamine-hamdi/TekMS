package com.edunex.backend.service;

import com.lowagie.text.Chunk;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.ColumnText;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfPageEventHelper;
import com.lowagie.text.pdf.PdfWriter;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Locale;

/** A tiny layer over OpenPDF: titles, lines, tables, signatures, page numbers and an optional watermark. */
public final class PdfBuilder {

    private static final Color HEAD = new Color(226, 232, 240);
    private static final Color INK = new Color(15, 23, 42);
    private static final Color BLUE = new Color(30, 64, 175);
    private static final Color MUTED = new Color(100, 116, 139);
    private static final Font TITLE = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 17, Font.BOLD, INK);
    private static final Font SUB = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12.5f, Font.BOLD, BLUE);
    private static final Font H2 = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11, Font.BOLD, INK);
    private static final Font NORMAL = FontFactory.getFont(FontFactory.HELVETICA, 9.5f, Font.NORMAL, INK);
    private static final Font BOLD = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9.5f, Font.BOLD, INK);
    private static final Font SMALL = FontFactory.getFont(FontFactory.HELVETICA, 8, Font.NORMAL, MUTED);
    private static final Font CELL = FontFactory.getFont(FontFactory.HELVETICA, 8.5f, Font.NORMAL, INK);
    private static final Font CELL_BOLD = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8.5f, Font.BOLD, INK);

    private final ByteArrayOutputStream out = new ByteArrayOutputStream();
    private final Document document;

    public PdfBuilder(boolean landscape, String footer, String watermark) {
        Rectangle page = landscape ? PageSize.A4.rotate() : PageSize.A4;
        document = new Document(page, 36, 36, 36, 48);
        try {
            PdfWriter writer = PdfWriter.getInstance(document, out);
            writer.setPageEvent(new Footer(clean(footer), watermark == null ? null : clean(watermark)));
            document.open();
        } catch (DocumentException e) {
            throw new IllegalStateException(e);
        }
    }

    // ---------- content ----------

    public PdfBuilder title(String text) {
        Paragraph p = new Paragraph(clean(text), TITLE);
        p.setSpacingAfter(2);
        return add(p);
    }

    public PdfBuilder subtitle(String text) {
        Paragraph p = new Paragraph(clean(text), SUB);
        p.setSpacingAfter(8);
        return add(p);
    }

    public PdfBuilder heading(String text) {
        Paragraph p = new Paragraph(clean(text), H2);
        p.setSpacingBefore(10);
        p.setSpacingAfter(4);
        return add(p);
    }

    public PdfBuilder text(String text) {
        return add(new Paragraph(clean(text), NORMAL));
    }

    public PdfBuilder bold(String text) {
        Paragraph p = new Paragraph(clean(text), BOLD);
        p.setSpacingBefore(4);
        return add(p);
    }

    public PdfBuilder muted(String text) {
        return add(new Paragraph(clean(text), SMALL));
    }

    public PdfBuilder pair(String label, String value) {
        Paragraph p = new Paragraph();
        p.add(new Chunk(clean(label) + " : ", BOLD));
        p.add(new Chunk(clean(value), NORMAL));
        return add(p);
    }

    public PdfBuilder spacer() {
        Paragraph p = new Paragraph(" ", SMALL);
        return add(p);
    }

    public PdfBuilder table(float[] widths, List<String> headers, List<List<String>> rows) {
        PdfPTable t = new PdfPTable(widths);
        t.setWidthPercentage(100);
        t.setHeaderRows(1);
        t.setSpacingBefore(3);
        t.setSpacingAfter(6);
        for (String h : headers) {
            PdfPCell c = new PdfPCell(new Phrase(clean(h), CELL_BOLD));
            c.setBackgroundColor(HEAD);
            c.setPadding(4);
            t.addCell(c);
        }
        for (List<String> row : rows) {
            for (int i = 0; i < headers.size(); i++) {
                PdfPCell c = new PdfPCell(new Phrase(clean(i < row.size() ? row.get(i) : ""), CELL));
                c.setPadding(3.5f);
                t.addCell(c);
            }
        }
        return add(t);
    }

    public PdfBuilder signatures(List<String> labels) {
        PdfPTable t = new PdfPTable(labels.size());
        t.setWidthPercentage(100);
        t.setSpacingBefore(24);
        for (String label : labels) {
            PdfPCell c = new PdfPCell(new Phrase(clean(label) + "\n\n\n\n", BOLD));
            c.setBorder(Rectangle.NO_BORDER);
            c.setPadding(6);
            t.addCell(c);
        }
        return add(t);
    }

    public byte[] build() {
        document.close();
        return out.toByteArray();
    }

    private PdfBuilder add(Element element) {
        try {
            document.add(element);
        } catch (DocumentException e) {
            throw new IllegalStateException(e);
        }
        return this;
    }

    // ---------- formatting helpers ----------

    public static String num(Double v, int decimals) {
        return v == null ? "-" : String.format(Locale.ROOT, "%." + decimals + "f", v);
    }

    public static String n(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
    }

    public static String verdict(String code) {
        if (code == null) {
            return "-";
        }
        return switch (code) {
            case "VALIDATED" -> "Validé";
            case "NOT_VALIDATED" -> "Non validé";
            case "PENDING" -> "En attente";
            case "COMPLETE" -> "Complète";
            case "DRAFT" -> "Brouillon";
            case "CALCULATED" -> "Calculé";
            case "PENDING_DELIBERATION" -> "En délibération";
            case "APPROVED" -> "Approuvé";
            case "PUBLISHED" -> "Publié";
            case "COMPLETED" -> "Clôturée";
            case "SCHEDULED" -> "Calendrier publié";
            default -> code;
        };
    }

    public static String typeLabel(String type) {
        return switch (type) {
            case "EXAM" -> "Examen";
            case "QUIZ" -> "Quiz";
            case "ASSIGNMENT" -> "Devoir";
            case "PROJECT" -> "Projet";
            case "PRACTICAL" -> "TP";
            case "RETAKE" -> "Rattrapage";
            default -> type;
        };
    }

    /** The standard PDF fonts cover Latin text: anything else is replaced so that a document never fails. */
    public static String clean(String s) {
        if (s == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\n' || (c >= 32 && c < 127) || (c >= 160 && c <= 255)) {
                sb.append(c);
            } else if (c == '\u2192') {
                sb.append("->");
            } else if (c == '\u2265') {
                sb.append(">=");
            } else if (c == '\u2264') {
                sb.append("<=");
            } else if ("\u20AC\u2026\u2018\u2019\u201C\u201D\u2013\u2014\u2022".indexOf(c) >= 0) {
                sb.append(c);
            } else if (Character.isWhitespace(c)) {
                sb.append(' ');
            } else {
                sb.append('?');
            }
        }
        return sb.toString();
    }

    private static final class Footer extends PdfPageEventHelper {
        private final String left;
        private final String watermark;
        private final Font mark = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 64, Font.BOLD, new Color(226, 232, 240));

        Footer(String left, String watermark) {
            this.left = left;
            this.watermark = watermark;
        }

        @Override
        public void onEndPage(PdfWriter writer, Document doc) {
            Rectangle page = doc.getPageSize();
            ColumnText.showTextAligned(writer.getDirectContent(), Element.ALIGN_LEFT, new Phrase(left, SMALL), doc.leftMargin(), 26, 0);
            ColumnText.showTextAligned(writer.getDirectContent(), Element.ALIGN_RIGHT, new Phrase("Page " + writer.getPageNumber(), SMALL),
                    page.getWidth() - doc.rightMargin(), 26, 0);
            if (watermark != null) {
                ColumnText.showTextAligned(writer.getDirectContentUnder(), Element.ALIGN_CENTER, new Phrase(watermark, mark),
                        page.getWidth() / 2, page.getHeight() / 2, 45);
            }
        }
    }
}