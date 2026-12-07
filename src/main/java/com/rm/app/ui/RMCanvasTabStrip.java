package com.rm.app.ui;

import java.awt.FlowLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JToggleButton;

import com.rm.app.RMAppContext;
import com.rm.app.log.RMLogger;

/**
 * The strip above the canvas: one button per open flow with its name, a
 * dirty marker, a lock marker and a close button.
 */
public class RMCanvasTabStrip extends JPanel {

	private static final long serialVersionUID = 1L;

	private final FlowDocumentManager manager;

	private ButtonGroup group = new ButtonGroup();

	public RMCanvasTabStrip(FlowDocumentManager manager) {
		super(new FlowLayout(FlowLayout.LEFT, 2, 0));
		this.manager = manager;
		setBorder(BorderFactory.createEmptyBorder(2, 2, 2, 2));
		manager.setListener(new Runnable() {
			public void run() {
				refresh();
			}
		});
		refresh();
	}

	/** Redraws the strip from the manager's document list. */
	public void refresh() {
		removeAll();
		group = new ButtonGroup();
		for (final FlowDocument doc : manager.documents()) {
			final JToggleButton button = new JToggleButton(doc.label());
			button.setSelected(doc == manager.active());
			button.addMouseListener(new MouseAdapter() {
				public void mousePressed(MouseEvent e) {
					if (SwingUtilitiesIsLeft(e)) {
						manager.switchTo(doc);
					}
				}
			});
			group.add(button);
			add(button);

			JButton close = new JButton("×");
			close.setMargin(new java.awt.Insets(0, 3, 0, 3));
			close.addMouseListener(new MouseAdapter() {
				public void mousePressed(MouseEvent e) {
					if (SwingUtilitiesIsLeft(e)) {
						manager.closeDocument(doc);
					}
				}
			});
			add(close);
		}
		revalidate();
		repaint();
	}

	private static boolean SwingUtilitiesIsLeft(MouseEvent e) {
		return javax.swing.SwingUtilities.isLeftMouseButton(e);
	}
}
