import SwiftUI
import UIKit

/// 原生液态玻璃背景层：iOS 26+/27 用系统 Liquid Glass（.glassEffect(.regular)），
/// 旧版回退 UIBlurEffect(.systemUltraThinMaterial)。
/// 放在 Compose 视图下层，Compose 根背景在 iOS 上画成透明/极淡白雾后即可透出。
/// 注意：系统玻璃只有在 iOS 26+（真机为佳）才可见，CI 只保证编译。
struct GlassBackground: UIViewRepresentable {
    func makeUIView(context: Context) -> UIView {
        let container = UIView()
        container.backgroundColor = .clear
        if #available(iOS 26.0, *) {
            let glass = UIVisualEffectView(effect: .glassEffect(.regular))
            glass.frame = container.bounds
            glass.autoresizingMask = [.flexibleWidth, .flexibleHeight]
            container.addSubview(glass)
        } else {
            let blur = UIVisualEffectView(effect: UIBlurEffect(style: .systemUltraThinMaterial))
            blur.frame = container.bounds
            blur.autoresizingMask = [.flexibleWidth, .flexibleHeight]
            container.addSubview(blur)
        }
        return container
    }

    func updateUIView(_ uiView: UIView, context: Context) {}
}
