package app.tachiredo.source

/**
 * The packages to install so that every source in [librarySources] has its extension. [available] and [installed]
 * map a package name to the ids of its sources.
 */
fun missingExtensionPackages(
    librarySources: Set<Long>,
    available: Map<String, List<Long>>,
    installed: Map<String, List<Long>>,
): Set<String> {
    val missing = librarySources - installed.values.flatten().toSet()
    return available.filter { (pkg, ids) -> pkg !in installed && ids.any { it in missing } }.keys
}
