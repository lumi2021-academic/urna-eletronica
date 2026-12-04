package com.ec_2025_1.urna.view;

import com.ec_2025_1.urna.domain.models.bulletinDocument.*;

import javax.swing.*;
import java.awt.*;
import java.util.Objects;

public final class BulletinView extends JFrame {

    public BulletinView(BulletinDocument document) {
        super("Boletim");

        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);

        BulletinRenderer renderer = new BulletinRenderer(document);

        JScrollPane scrollPane = new JScrollPane(renderer);
        scrollPane.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);
        scrollPane.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);

        ImageIcon icon = new ImageIcon(Objects.requireNonNull(getClass().getResource("/icons/boletim-icon.png")));
        setIconImage(icon.getImage());

        setContentPane(scrollPane);

        var size = getPreferredSize();
        setSize(size.width + 24, 700);
        setLocationRelativeTo(null);
    }

    private final class BulletinRenderer extends JPanel {

        private static final int PADDING = 12;
        private static final int LINE_HEIGHT = 20;
        private static final int QRCODE_SIZE = 300;

        private final BulletinDocument document;

        public BulletinRenderer(BulletinDocument document) {
            this.document = document;

            setBackground(Color.WHITE);
            setForeground(Color.BLACK);
            setFont(new Font(Font.MONOSPACED, Font.PLAIN, 14));
        }

        @Override
        public Dimension getPreferredSize() {
            FontMetrics metrics = getFontMetrics(getFont());

            int width = metrics.charWidth('M') * 40 + PADDING;
            int height = PADDING * 2;

            for (BulletinElement element : document.elements()) {
                height += switch (element) {
                    case BulletinEmptyLine empty -> LINE_HEIGHT;
                    case BulletinLine line -> LINE_HEIGHT;
                    case BulletinQrCode qr -> QRCODE_SIZE;
                    default -> 0;
                };
            }

            return new Dimension(width, height);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);

            Graphics2D g = (Graphics2D) graphics.create();

            try {
                g.setRenderingHint(
                        RenderingHints.KEY_TEXT_ANTIALIASING,
                        RenderingHints.VALUE_TEXT_ANTIALIAS_ON
                );

                FontMetrics metrics = g.getFontMetrics();
                int y = PADDING + metrics.getAscent();

                for (BulletinElement element : document.elements()) {
                    switch (element) {

                        case BulletinEmptyLine empty: {
                            y += LINE_HEIGHT;
                        } break;

                        case BulletinLine line: {
                            int style = switch (line.textMode()) {
                                case Normal -> Font.PLAIN;
                                case Bold -> Font.BOLD;
                                case Italic -> Font.ITALIC;
                            };

                            g.setFont(getFont().deriveFont(style));
                            g.setColor(getForeground());

                            g.drawString(line.content(), PADDING, y);
                            y += LINE_HEIGHT;
                        } break;

                        case BulletinQrCode qrElement: {
                            boolean[][] matrix = qrElement.getQrCodeData();
                            int modules = matrix.length;

                            int cell = Math.max(1, QRCODE_SIZE / modules);
                            int box = cell * modules;

                            int x0 = getWidth() - PADDING - box - 12;
                            int y0 = y;

                            g.setColor(Color.WHITE);
                            g.fillRect(x0, y0, box, box);

                            g.setColor(Color.BLACK);
                            for (int r = 0; r < modules; r++) {
                                for (int c = 0; c < modules; c++) {
                                    if (matrix[r][c]) {
                                        g.fillRect(x0 + (c * cell), y0 + (r * cell), cell, cell);
                                    }
                                }
                            }

                            y += box + PADDING;
                        } break;

                        default: {} break;
                    }
                }
            } finally {
                g.dispose();
            }
        }
    }
}
