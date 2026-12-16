// Classe chaque image d'un dossier avec le framework Vision de macOS (local) : sortie JSON {fichier: [[étiquette, confiance]…]}
import Foundation
import Vision
let dir = CommandLine.arguments[1]
let files = try FileManager.default.contentsOfDirectory(atPath: dir).filter { $0.hasSuffix(".jpg") }.sorted()
var out: [String: [[String]]] = [:]
for f in files {
    let url = URL(fileURLWithPath: dir).appendingPathComponent(f)
    let req = VNClassifyImageRequest()
    let h = VNImageRequestHandler(url: url, options: [:])
    do { try h.perform([req]) } catch { out[f] = []; continue }
    let top = (req.results ?? []).filter { $0.confidence > 0.05 }.prefix(12)
    out[f] = top.map { [$0.identifier, String(format: "%.3f", $0.confidence)] }
}
let data = try JSONSerialization.data(withJSONObject: out, options: [.sortedKeys])
FileManager.default.createFile(atPath: CommandLine.arguments[2], contents: data)
print("\(files.count) images classées")
