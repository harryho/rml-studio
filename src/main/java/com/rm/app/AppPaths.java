package com.rm.app;

import java.io.File;

/**
 * Resolves the file locations stored in flow files against the application
 * root.
 *
 * <p>Flows are written by the era encoder, which persisted whatever the user
 * picked at import time. The shipped demos now carry portable relative paths
 * ({@code demo/data/alumni1.txt}); user flows may still carry an absolute path,
 * which is the user's explicit choice and passes through untouched.
 */
public final class AppPaths {

	private AppPaths() {
	}

	/**
	 * @param root     the application root, may be {@code null}
	 * @param location the location as stored in the flow file, may be
	 *                 {@code null}
	 * @return the absolute path when the location resolves under {@code root};
	 *         otherwise the original location unchanged, so R reports the
	 *         honest "cannot open file" error instead of a guessed path
	 */
	public static String resolve(String root, String location) {
		if (root == null || location == null || location.trim().length() == 0) {
			return location;
		}
		String candidate = location.replace('\\', '/');
		if (isAbsolute(candidate)) {
			return location;
		}
		File resolved = new File(new File(root), candidate);
		return resolved.exists() ? resolved.getAbsolutePath() : location;
	}

	/** Drive-letter and root-relative paths, plus UNC shares. */
	static boolean isAbsolute(String path) {
		return path.matches("^[A-Za-z]:.*") || path.startsWith("/")
				|| path.startsWith("//");
	}
}
