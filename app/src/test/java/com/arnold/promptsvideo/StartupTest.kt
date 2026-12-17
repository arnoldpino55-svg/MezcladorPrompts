package com.arnold.promptsvideo

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** Revisiones que habrían detectado el cierre al abrir de la versión 1.1. */
class StartupTest {
    private fun parse(path: String) =
        DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder().parse(File(path))

    private val androidNs = "http://schemas.android.com/apk/res/android"

    @Test fun bottomNavHasAtMostFiveItems() {
        // Material BottomNavigationView.getMaxItemCount() == 5; con 6 lanza
        // IllegalArgumentException "Maximum number of items supported by BottomNavigationView is 5".
        val doc = parse("src/main/res/menu/bottom_nav.xml")
        val items = doc.getElementsByTagName("item")
        println("items en bottom_nav.xml: " + items.length)
        assertTrue("BottomNavigationView admite máximo 5 pestañas, hay " + items.length, items.length <= 5)
        assertTrue(items.length >= 1)
    }

    @Test fun bottomNavItemsHaveIdIconAndTitleAndResourcesExist() {
        val doc = parse("src/main/res/menu/bottom_nav.xml")
        val items = doc.getElementsByTagName("item")
        val ids = mutableSetOf<String>()
        for (i in 0 until items.length) {
            val e = items.item(i) as org.w3c.dom.Element
            val id = e.getAttributeNS(androidNs, "id")
            val icon = e.getAttributeNS(androidNs, "icon")
            val title = e.getAttributeNS(androidNs, "title")
            assertTrue("item sin id", id.startsWith("@+id/"))
            assertTrue("id repetido $id", ids.add(id))
            assertTrue("item sin título", title.isNotBlank())
            assertTrue("item sin icono", icon.startsWith("@drawable/"))
            val f = File("src/main/res/drawable/" + icon.removePrefix("@drawable/") + ".xml")
            assertTrue("falta el icono " + f, f.exists())
            // el icono debe ser un vector válido
            assertEquals("vector", parse(f.path).documentElement.tagName)
        }
        // Todas las secciones siguen accesibles: 5 pestañas + botón Respaldo arriba
        assertEquals(setOf("@+id/nav_lib", "@+id/nav_tpl", "@+id/nav_gen", "@+id/nav_fav", "@+id/nav_hist"), ids)
    }

    @Test fun manifestLauncherAndThemeExist() {
        val doc = parse("src/main/AndroidManifest.xml")
        val acts = doc.getElementsByTagName("activity")
        assertEquals(1, acts.length)
        val app = doc.getElementsByTagName("application").item(0) as org.w3c.dom.Element
        val theme = app.getAttributeNS(androidNs, "theme")
        assertEquals("@style/AppTheme", theme)
        val styles = parse("src/main/res/values/strings.xml")
        val names = (0 until styles.getElementsByTagName("style").length).map {
            (styles.getElementsByTagName("style").item(it) as org.w3c.dom.Element).getAttribute("name")
        }
        assertTrue(names.contains("AppTheme"))
        assertTrue(File("src/main/res/drawable/ic_launcher.xml").exists())
        // sin permiso de internet
        assertEquals(0, doc.getElementsByTagName("uses-permission").length)
    }

    @Test fun bundledTemplatesJsonLoads() {
        val cat = TplCatalog.parse(File("src/main/assets/plantillas.json").readText())
        assertEquals(37, cat.prompts.size)
        cat.prompts.forEach { assertTrue(it.id, it.text.isNotBlank()); assertTrue(it.id, it.textEs.isNotBlank()) }
        // carga sobre datos antiguos (versión 1.0) sin perder nada
        val d = Store.fromJson("""{"app":"MezcladorPrompts","version":1,"seeded":true,"prompts":[{"id":"a","text":"Mi prompt guardado, wide shot","tags":["mio"],"favorite":true}],"history":[{"id":"h","text":"Generado","negative":"","favorite":false}]}""")
        assertTrue(Store.addTemplates(d, cat))
        assertEquals(1 + 37, d.prompts.size)
        assertTrue(d.prompts.first().favorite)
        assertEquals(1, d.history.size)
    }

    @Test fun corruptedOrOddSavedDataDoesNotCrashParsing() {
        val d = Store.fromJson("""{"prompts":[{"text":"x","tags":"a, b","parts":"raro"},{"prompt":"y"},"suelto"],"history":[]}""")
        assertEquals(2, d.prompts.size)
        assertEquals(listOf("a", "b"), d.prompts[0].tags)
    }
}
