package xmi.parser;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

import org.eclipse.emf.common.util.URI;
import org.eclipse.emf.ecore.*;
import org.eclipse.emf.ecore.resource.*;
import org.eclipse.emf.ecore.resource.impl.ResourceSetImpl;
import org.eclipse.emf.ecore.xmi.impl.XMIResourceFactoryImpl;

public class XMItoSVG {

    public static void main(String[] args) {

        String ecorePath = "C:\\Users\\DeLL\\eclipse-workspace\\XMItoSVG\\model\\LDP.ecore";
        String xmiPath   = "C:\\Users\\DeLL\\eclipse-workspace\\XMItoSVG\\model\\processus.xmi";

        Path outDir = Paths.get("output");
        Path outFile = outDir.resolve("processus.svg");
        
        try {
        	//Initialisation EMF 
            ResourceSet resourceSet = new ResourceSetImpl();
            //On enregistre les extensions .xmi et .ecore pour que EMF sache comment les lire.
            resourceSet.getResourceFactoryRegistry().getExtensionToFactoryMap()
                    .put("xmi", new XMIResourceFactoryImpl());
            resourceSet.getResourceFactoryRegistry().getExtensionToFactoryMap()
                    .put("ecore", new XMIResourceFactoryImpl());
            
            
            //Charger le méta-modèle Ecore
            Resource ecoreRes = resourceSet.getResource(URI.createFileURI(ecorePath), true);
            EPackage ePackage = (EPackage) ecoreRes.getContents().get(0);
            resourceSet.getPackageRegistry().put(ePackage.getNsURI(), ePackage);

            
            //Charger le fichier XMI
            Resource xmiRes = resourceSet.getResource(URI.createFileURI(xmiPath), true);
            if (xmiRes.getContents().isEmpty()) {
                System.err.println("❌ Le fichier XMI est vide !");
                return;
            }
            
            EObject processus = xmiRes.getContents().get(0);
            //charger tous les elemnt de processus  debut fin activité
            //classe générique EMF pour tout objet du modèle.
            List<EObject> allElements = processus.eContents();
            
          //Séparer Début, Fin et Activités
            EObject debut = null;
            EObject fin = null;
            List<EObject> activites = new ArrayList<>();

            for (EObject e : allElements) {
                String type = e.eClass().getName().toLowerCase();
                switch (type) {
                    case "debut" -> debut = e;
                    case "fin" -> fin = e;
                    case "activites" -> activites.add(e);
                }
            }
            if (debut == null || fin == null) {
                System.err.println("❌ Le modèle ne contient pas de Début ou de Fin !");
                return;
            }
            // Trouver la première activité via <debut reference="...">
            EObject current = null;
            EStructuralFeature refFeat = debut.eClass().getEStructuralFeature("reference");
            if (refFeat != null) {
            	//l’activité de départ du processus.
                Object ref = debut.eGet(refFeat);
                if (ref instanceof EObject) current = (EObject) ref;
            }

            if (current == null) {
                System.err.println("⚠️ Impossible de trouver l'activité de début !");
                return;
            }

            // Construire la séquence des activités via “suivante” de puis debut vers fin
            List<EObject> ordered = new ArrayList<>();
            ordered.add(debut);

            while (current != null) {
                ordered.add(current);

                EStructuralFeature suivante = current.eClass().getEStructuralFeature("suivante");
                EObject next = null;
                if (suivante != null) {
                    Object val = current.eGet(suivante);
                    if (val instanceof EObject) next = (EObject) val;
                }
                if (next == null) break;
                current = next;
            }
            ordered.add(fin);

            // --- SVG ---
            StringBuilder svg = new StringBuilder();
            svg.append("<?xml version='1.0' encoding='UTF-8'?>\n");
            svg.append("<svg xmlns='http://www.w3.org/2000/svg' width='1600' height='400'>\n");

            svg.append("  <defs>\n");
            svg.append("    <marker id='arrow' markerWidth='10' markerHeight='10' refX='8' refY='3' orient='auto' markerUnits='strokeWidth'>\n");
            svg.append("      <path d='M0,0 L0,6 L9,3 z' fill='black'/>\n");
            svg.append("    </marker>\n");
            svg.append("  </defs>\n");

            svg.append("  <style>\n");
            svg.append("    .text { font-family: Arial; font-size: 14px; }\n");
            svg.append("  </style>\n");

            int startX = 100;
            int y = 200;
            int spacing = 160;
            //parcourir la sequences ordred
            for (int i = 0; i < ordered.size(); i++) {
			    EObject obj = ordered.get(i);
			    String type = obj.eClass().getName().toLowerCase();
			    String label = type;
			
			    if (obj.eClass().getEStructuralFeature("nom") != null) {
			        Object val = obj.eGet(obj.eClass().getEStructuralFeature("nom"));
			        if (val != null) label = "Activité " + val.toString();
			    }
			
			    int centerX = startX + i * spacing;
			    int leftX = centerX - 50;
			    int rightX = centerX + 50;
			    int circleLeft = centerX - 25;
			    int circleRight = centerX + 25;
			
			    // Dessiner le nœud
			    switch (type) {
			        case "debut" -> {
			            svg.append(String.format(" <circle cx='%d' cy='%d' r='25' fill='lightgreen' stroke='black'/>\n", centerX, y));
			            svg.append(String.format(" <text class='text' x='%d' y='%d' text-anchor='middle'>Début</text>\n", centerX, y + 5));
			        }
			        case "fin" -> {
			            svg.append(String.format(" <circle cx='%d' cy='%d' r='25' fill='lightcoral' stroke='black'/>\n", centerX, y));
			            svg.append(String.format(" <text class='text' x='%d' y='%d' text-anchor='middle'>Fin</text>\n", centerX, y + 5));
			        }
			        default -> {
			            svg.append(String.format(" <rect x='%d' y='%d' width='100' height='50' fill='lightblue' stroke='black' rx='10'/>\n",
			                    leftX, y - 25));
			            svg.append(String.format(" <text class='text' x='%d' y='%d' text-anchor='middle'>%s</text>\n",
			                    centerX, y + 5, escapeXml(label)));
			        }
			    }
			
			    // --- Dessiner la flèche  ---
			    if (i < ordered.size() - 1) {
			        int nextCenterX = startX + (i + 1) * spacing;
			        int nextLeftX = nextCenterX - 50;
			        int nextCircleLeft = nextCenterX - 25;
			
			        int x1, x2;
			
			        // Point de départ : bord droit du nœud actuel
			        if (type.equals("debut") || type.equals("fin")) {
			            x1 = centerX + 25; // bord droit du cercle
			        } else {
			            x1 = rightX; // bord droit du rectangle
			        }
			
			        // Point d'arrivée : bord gauche du nœud suivant
			        String nextType = ordered.get(i + 1).eClass().getName().toLowerCase();
			        if (nextType.equals("debut") || nextType.equals("fin")) {
			            x2 = nextCenterX - 25; // bord gauche du cercle
			        } else {
			            x2 = nextLeftX; // bord gauche du rectangle
			        }
			
			        svg.append(String.format(
			            " <line x1='%d' y1='%d' x2='%d' y2='%d' stroke='black' stroke-width='1.5' marker-end='url(#arrow)' />\n",
			            x1, y, x2, y));
			    }
			}

            svg.append("</svg>\n");

            if (!Files.exists(outDir)) Files.createDirectories(outDir);
            try (BufferedWriter writer = Files.newBufferedWriter(outFile, StandardCharsets.UTF_8)) {
                writer.write(svg.toString());
            }

            System.out.println("✅ SVG généré avec succès : " + outFile.toAbsolutePath());

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static String escapeXml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }
}
