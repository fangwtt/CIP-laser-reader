import SwiftUI
import UIKit

/// 原生玻璃背景层。
/// 当前用 UIBlurEffect（全 SDK 可编译，先保证出包解决连接问题）；
/// 待 CI 指定 Xcode 26.3 后再启用 iOS 26+/27 系统液态玻璃 .glassEffect(.regular)。
struct GlassBackground: UIViewRepresentable {
    func makeUIView(context: Context) -> UIView {
        let container = UIView()
        container.backgroundColor = .clear
        let blur = UIVisualEffectView(effect: UIBlurEffect(style: .systemUltraThinMaterial))
        blur.frame = container.bounds
        blur.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        container.addSubview(blur)
        // TODO(iOS 26+/27 Liquid Glass): 切换到系统玻璃层，见 docs/IOS-LIQUID-GLASS.md
        return container
    }

    func updateUIView(_ uiView: UIView, context: Context) {}
}
