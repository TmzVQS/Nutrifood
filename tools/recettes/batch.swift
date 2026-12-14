import Foundation
import Translation
// Usage : batch entree.json sortie.json — entree : [{"k": clé, "l": langue, "t": texte}], sortie : {clé: traduction} (reprise possible)
@main struct B { static func main() async throws {
    let a = CommandLine.arguments
    let items = try JSONSerialization.jsonObject(with: Data(contentsOf: URL(fileURLWithPath: a[1]))) as! [[String: String]]
    let outURL = URL(fileURLWithPath: a[2])
    var done = ((try? JSONSerialization.jsonObject(with: Data(contentsOf: outURL))) as? [String: String]) ?? [:]
    let todo = items.filter { done[$0["k"]!] == nil }
    let byLang = Dictionary(grouping: todo) { $0["l"]! }
    for (lang, list) in byLang {
        let s = TranslationSession(installedSource: Locale.Language(identifier: lang), target: Locale.Language(identifier: "fr"))
        var i = 0
        while i < list.count {
            let chunk = Array(list[i..<min(i + 40, list.count)])
            let reqs = chunk.map { TranslationSession.Request(sourceText: $0["t"]!, clientIdentifier: $0["k"]!) }
            do {
                for r in try await s.translations(from: reqs) { done[r.clientIdentifier!] = r.targetText }
            } catch {
                // Un texte refusé ne bloque pas les autres : un par un
                for q in reqs { if let r = try? await s.translate(q.sourceText) { done[q.clientIdentifier!] = r.targetText } }
            }
            i += chunk.count
            if i % 400 < 40 || i >= list.count {
                try JSONSerialization.data(withJSONObject: done).write(to: outURL)
                print(lang, i, "/", list.count); fflush(stdout)
            }
        }
    }
    try JSONSerialization.data(withJSONObject: done).write(to: outURL)
}}
