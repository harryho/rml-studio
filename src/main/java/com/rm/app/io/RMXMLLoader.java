package com.rm.app.io;

import java.awt.Color;
import java.awt.geom.Rectangle2D;
import java.beans.XMLDecoder;
import java.io.BufferedInputStream;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.net.URL;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

import javax.swing.ImageIcon;

import org.jgraph.graph.AttributeMap;
import org.jgraph.graph.GraphConstants;
import org.jgraph.graph.GraphLayoutCache;
import org.jgraph.graph.GraphModel;

import com.rm.app.RMAppConst;
import com.rm.app.RMAppContext;
import com.rm.app.RMResources;
import com.rm.app.graph.RMCellViewFactory;
import com.rm.app.graph.RMGraphCell;
import com.rm.app.graph.RMModel;
import com.rm.app.log.RMLogger;
import com.rm.app.ui.action.ActionHelper;

/**
 * Load research map from xml file.
 * 
 * 
 */
public class RMXMLLoader {

	public static boolean loadXML(String fileName) throws Exception {
		Object file = readFile(fileName);
		if (file == null) {
			// the decoder swallows its exceptions into a listener that says
			// nothing; a silent null here once cost a GUI gate - surface it
			RMLogger.warn("flow decode produced nothing for " + fileName
					+ " - the decoder's exception (if any) was logged above");
			return false;
		}
		// the swap goes through the one helper so the model-bound
		// listeners re-bind - the decoded cache carries its own model,
		// and a plain setGraphLayoutCache would leave undo, the status
		// bar and the pane's scale hooks deaf
		com.rm.app.r.RHelper.attachCanvasCache((GraphLayoutCache) file);
		int inserted = insertDecoded((GraphLayoutCache) file,
				RMAppContext.getGraph());
		RMLogger.info("loadXML ok: file decoded, " + inserted + " cells inserted");
		return true;
	}

	/**
	 * Installs a decoded layout cache on the given graph: the factory goes
	 * back on (the decoded cache's own view registry is empty until the
	 * factory rebuilds the views from its model), every cell is prepped
	 * (icons re-resolved against this jar, bounds restored, ports accepted)
	 * and re-inserted so real views exist. Shared by the open path and by
	 * the queued start's scratch canvas.
	 */
	public static int insertDecoded(GraphLayoutCache decoded, org.jgraph.JGraph graph) {
		graph.setGraphLayoutCache(decoded);
		RMCellViewFactory cellViewFactory = (RMCellViewFactory) RMAppContext
				.get(RMAppConst.RM_GRAPH_CELL_VIEW_FACTORY);
		if (cellViewFactory == null) {
			cellViewFactory = new RMCellViewFactory();
		}
		GraphLayoutCache cache = graph.getGraphLayoutCache();
		cache.setFactory(cellViewFactory);

		Map map = new HashMap();

		Iterator iterator2 = cache.getVisibleSet().iterator();
		Object[] cells = new Object[cache.getVisibleSet().size()];
		int i = 0;
		while (iterator2.hasNext()) {
			Object object = iterator2.next();
			if (object instanceof RMGraphCell) {
				RMGraphCell cell = (RMGraphCell) object;
				cell.setAllowsChildren(true);
				AttributeMap atts = cell.getAttributes();
				RMLogger.debug(atts);

				Set keySet = atts.keySet();
				Iterator keyIterator = keySet.iterator();
				Map newAtt = new HashMap();

				while (keyIterator.hasNext()) {
					String key = (String) keyIterator.next();
					Object value = atts.get(key);

					if (GraphConstants.ICON.equals(key)) {
						URL url = null;
						String strURL = value.toString();
						if (value instanceof ImageIcon) {
							// era files may carry the icon as a decoded
							// ImageIcon object whose image points at the
							// authoring machine; its description retains
							// the original path - recover it so the icon
							// resolves against this jar instead of being
							// skipped as broken.
							String desc = ((ImageIcon) value)
									.getDescription();
							if (desc != null && desc.trim().length() > 0) {
								strURL = desc;
							}
						}
						String imgName = strURL.substring(strURL
								.lastIndexOf("/") + 1, strURL.length());
						String path = RMResources
								.getString(RMAppConst.RM_COMPONENT_ICON_PATH);
						String res = path + imgName;
						// jar classpath roots cannot resolve leading-slash
						// names (the era dir-rooted classpath normalized the
						// double slash) - same treatment as RMGraphFactory.
						if (res.startsWith("/")) {
							res = res.substring(1);
						}
						url = ClassLoader.getSystemResource(res);
						if (url == null) {
							// era flows carry icon paths from the authoring
							// machine; the era dir classpath matched the
							// basename case-insensitively (NTFS), a jar is
							// exact-match. Resolve against the real entry
							// casing of the icon package once.
							url = resolveIconCaseInsensitive(res);
						}
						if (url == null) {
							// Jar entries are case-sensitive; era files
							// carry mixed-case basenames (dataModel.jpg
							// vs the jar's datamodel.jpg). A plain
							// lowercased retry needs no CodeSource -
							// jpackage launchers leave it unpopulated,
							// which silently emptied the map fallback
							// above (live evidence 2026-11-19: no WARN,
							// icon skipped in-app).
							url = ClassLoader.getSystemResource(res
									.toLowerCase());
						}
						if (url != null) {
							ImageIcon analysisIcon = new ImageIcon(url);
							GraphConstants.setIcon(newAtt, analysisIcon);
						}
						// an unresolvable icon must not kill the whole
						// flow open (era ImageIcon(bad path) degraded to a
						// broken icon without throwing).
					}

				}
				// Add a Bounds Attribute to the Map
				GraphConstants.setBounds(newAtt, new Rectangle2D.Double(
						cell.getPosX(), cell.getPosY(), 50, 50));
				// Make sure the cell is resized on insert
				GraphConstants.setResize(newAtt, true);
				// Add a nice looking gradient background
				GraphConstants.setGradientColor(newAtt, Color.WHITE);
				// Add a Border Color Attribute to the Map
				GraphConstants.setBorderColor(newAtt, Color.WHITE);
				// Add a White Background
				GraphConstants.setBackground(newAtt, Color.white);
				// Make Vertex Opaque
				GraphConstants.setOpaque(newAtt, true);

				cell.getAttributes().applyMap(newAtt);
				cells[i++] = cell;
			} else {
				cells[i++] = object;
			}
		}

		graph.getGraphLayoutCache().insert(cells);
		return i;
	}


	public static InputStream getInputStream(String uri)
			throws MalformedURLException, FileNotFoundException, IOException {

		URL url = RMResources.class.getResource(uri);
		try {
			return new BufferedInputStream(url.openStream());
		} catch (Exception e) {
			return new BufferedInputStream(ActionHelper.isURL(uri) ? new URL(
					uri).openStream() : new FileInputStream(uri));
		}
	}

	public static Object readFile(String uri) throws Exception{

		InputStream in = getInputStream(uri);
		Object file = readObject(in);
		in.close();

		return file;
	}

	public static Object readObject(InputStream in) throws Exception {
		XMLDecoder dec = new XMLDecoder(in, null, e -> RMLogger
				.warn("flow decode exception: " + e));
		Object obj = null;
		if (dec != null) {
			obj = dec.readObject();
			dec.close();

		}
		return obj;

	}

	/**
	 * Case-insensitive icon resolution for era flow files. Era flows carry
	 * icon paths written on the authoring machine; the era dir-rooted
	 * classpath resolved the basename case-insensitively (NTFS), while a jar
	 * classpath is exact-match. Returns a URL for the real entry casing, or
	 * null when the icon package (or the basename) is genuinely absent.
	 */
	private static volatile Map<String, String> iconCaseMap;

	private static URL resolveIconCaseInsensitive(String res) {
		try {
			if (iconCaseMap == null) {
				int slash = res.lastIndexOf('/');
				String dir = slash >= 0 ? res.substring(0, slash + 1) : "";
				Map<String, String> m = new HashMap<String, String>();
				java.security.CodeSource cs = RMXMLLoader.class
						.getProtectionDomain().getCodeSource();
				if (cs != null && cs.getLocation() != null) {
					java.util.jar.JarFile jar = new java.util.jar.JarFile(
							new java.io.File(cs.getLocation().toURI()));
					try {
						java.util.Enumeration<java.util.jar.JarEntry> entries = jar
								.entries();
						while (entries.hasMoreElements()) {
							String name = entries.nextElement().getName();
							if (name.startsWith(dir) && name.length() > dir
									.length() && name.indexOf('/', dir.length()) < 0) {
								m.put(name.substring(dir.length())
										.toLowerCase(), name);
							}
						}
					} finally {
						jar.close();
					}
				}
				iconCaseMap = m;
			}
			int slash = res.lastIndexOf('/');
			String dir = slash >= 0 ? res.substring(0, slash + 1) : "";
			String mapped = iconCaseMap.get(res.substring(dir.length())
					.toLowerCase());
			if (mapped != null) {
				return ClassLoader.getSystemResource(dir + mapped);
			}
		} catch (Exception e) {
			RMLogger.warn("icon case-insensitive resolution failed: " + e);
		}
		return null;
	}

}
