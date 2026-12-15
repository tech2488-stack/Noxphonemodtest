// The committed state is always 1.21.11-fabric (vcsVersion). Switching the active version rewrites the //? comments
// in src/; switch back before committing. Every version builds without switching: :26.4-fabric:build and so on.
stonecutter active "1.21.11-fabric"

// See https://stonecutter.kikugie.dev/wiki/config/params
stonecutter parameters {
    // Loader constants for //? if fabric { ... } once NeoForge nodes exist.
    constants.match(current.project.substringAfterLast('-'), "fabric", "neoforge")
}
