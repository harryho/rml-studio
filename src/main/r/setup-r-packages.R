#!/usr/bin/env Rscript
# RML Studio R package setup (stack policy §6; census K-4).
# Era pins keep the embedded statement texts byte-identical (Verified on R 4.3.3:
# sem 0.9-21 provides specify.model(); car 1.2-9 provides ncv.test()/durbin.watson()).
lib <- Sys.getenv("R_LIBS_USER"); if (nzchar(lib)) dir.create(lib, recursive=TRUE, showWarnings=FALSE)
pin <- function(pkg, ver) {
  # ver uses the DASHED CRAN archive form (sem_0.9-21.tar.gz) — dots-only names 404 (F7).
  if (requireNamespace(pkg, quietly=TRUE) && utils::packageVersion(pkg) == package_version(ver)) return(invisible())
  url <- sprintf("https://cloud.r-project.org/src/contrib/Archive/%s/%s_%s.tar.gz", pkg, pkg, ver)
  install.packages(url, repos=NULL, type="source")
}
if (!requireNamespace("nlme", quietly=TRUE)) install.packages("nlme")
# Rserve (the side-car server binary, policy §5) — modern version; not parity-bearing.
# Installs into the user lib when the site lib is not writable (P1 spike, hazard row 2.1).
if (!requireNamespace("Rserve", quietly=TRUE)) install.packages("Rserve")
pin("sem", "0.9-21"); pin("car", "1.2-9")
ok <- function(pkg) {
  if (!requireNamespace(pkg, quietly=TRUE)) stop("MISSING: ", pkg)
  cat("OK:", pkg, as.character(utils::packageVersion(pkg)), "\n")
}
ok("nlme"); ok("sem"); ok("car"); ok("Rserve")
cat("setup complete\n")
