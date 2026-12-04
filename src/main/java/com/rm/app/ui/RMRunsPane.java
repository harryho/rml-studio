package com.rm.app.ui;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

import com.rm.app.r.RHelper;
import com.rm.app.r.RunSession;

/**
 * The runs list: every session of this application run with its state,
 * timings and outcome. Show canvas puts the session's snapshot back, Show
 * output raises its windows, Stop stops a running one, Remove discards a
 * finished one.
 */
public class RMRunsPane extends JPanel {

	private static final long serialVersionUID = 1L;

	private final DefaultListModel<RunSession> listModel = new DefaultListModel<RunSession>();

	private final JList<RunSession> list = new JList<RunSession>(listModel);

	private final JButton showCanvas = new JButton("Show canvas");

	private final JButton showOutput = new JButton("Show output");

	private final JButton stop = new JButton("Stop");

	private final JButton remove = new JButton("Remove");

	private final SimpleDateFormat time = new SimpleDateFormat("HH:mm:ss");

	private final Timer refresh = new Timer(500, new java.awt.event.ActionListener() {
		public void actionPerformed(java.awt.event.ActionEvent e) {
			refresh();
		}
	});

	public RMRunsPane() {
		super(new BorderLayout());
		JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT));
		buttons.add(showCanvas);
		buttons.add(showOutput);
		buttons.add(stop);
		buttons.add(remove);
		add(buttons, BorderLayout.NORTH);
		list.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
		add(new JScrollPane(list), BorderLayout.CENTER);
		list.addMouseListener(new MouseAdapter() {
			public void mouseClicked(MouseEvent e) {
				if (e.getClickCount() == 2) {
					showCanvas();
				}
			}
		});
		showCanvas.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent e) {
				showCanvas();
			}
		});
		showOutput.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent e) {
				RunSession s = selected();
				if (s != null) {
					s.showOutputWindows();
				}
			}
		});
		stop.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent e) {
				RHelper.stopReasearchFlow();
			}
		});
		remove.addActionListener(new java.awt.event.ActionListener() {
			public void actionPerformed(java.awt.event.ActionEvent e) {
				RunSession s = selected();
				if (s != null && s.isFinished()) {
					RHelper.removeSession(s);
				} else if (s != null) {
					JOptionPane.showMessageDialog(RMRunsPane.this,
							"\"" + s.flowName + "\" is still running.");
				}
			}
		});
		refresh();
		refresh.start();
	}

	private RunSession selected() {
		return list.getSelectedValue();
	}

	private void showCanvas() {
		RunSession s = selected();
		if (s != null && s.snapshot != null) {
			RHelper.showSession(s);
		}
	}

	private void refresh() {
		Object selected = list.getSelectedValue();
		List<RunSession> sessions = RHelper.sessions();
		listModel.clear();
		for (RunSession s : sessions) {
			listModel.addElement(s);
		}
		if (selected != null) {
			for (int i = 0; i < listModel.size(); i++) {
				if (listModel.get(i) == selected) {
					list.setSelectedIndex(i);
					break;
				}
			}
		}
		RunSession s = selected();
		showCanvas.setEnabled(s != null && s.snapshot != null);
		showOutput.setEnabled(s != null && s.hasOutputWindows());
		stop.setEnabled(s != null && s.isRunning());
		remove.setEnabled(s != null && s.isFinished());
		list.repaint();
	}
}
