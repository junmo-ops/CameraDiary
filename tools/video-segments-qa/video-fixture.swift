import AVFoundation
import Foundation
let video = AVURLAsset(url: URL(fileURLWithPath: "sdk/emulator/resources/default.mp4"))
let audio = AVURLAsset(url: URL(fileURLWithPath: "playback-fixture.m4a"))
let clip = AVMutableComposition()
let v = clip.addMutableTrack(withMediaType: .video, preferredTrackID: kCMPersistentTrackID_Invalid)!
let a = clip.addMutableTrack(withMediaType: .audio, preferredTrackID: kCMPersistentTrackID_Invalid)!
let sourceV = video.tracks(withMediaType: .video).first!
let sourceA = audio.tracks(withMediaType: .audio).first!
let total = CMTime(seconds: 306, preferredTimescale: 600)
for (out, src) in [(v, sourceV), (a, sourceA)] {
    var start = CMTime.zero
    while start < total {
        let length = min(src.timeRange.duration, total - start)
        try out.insertTimeRange(CMTimeRange(start: src.timeRange.start, duration: length), of: src, at: start)
        start = start + length
    }
}
v.preferredTransform = CGAffineTransform(rotationAngle: .pi/2)
let exporter = AVAssetExportSession(asset: clip, presetName: AVAssetExportPresetPassthrough)!
let result = URL(fileURLWithPath: "segment-fixture.mp4")
try? FileManager.default.removeItem(at: result)
exporter.outputURL = result
exporter.outputFileType = .mp4
let signal = DispatchSemaphore(value: 0)
exporter.exportAsynchronously { signal.signal() }
signal.wait()
guard exporter.status == .completed else { fatalError(String(describing: exporter.error)) }
print("Fixture exported")
