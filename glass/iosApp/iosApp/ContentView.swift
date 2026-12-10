import UIKit
import SwiftUI
import CipReader

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

struct ContentView: View {
    var body: some View {
        // GeometryReader/ZStack 铺满整屏（含状态栏/底部），消除上下白边；
        // 底层原生玻璃（iOS 26+/27 Liquid Glass，旧版 ultraThinMaterial 模糊），
        // 上叠 20% 白 tint，最上层 Compose（iOS 上根背景透明，玻璃透出）。
        // Compose 侧自行处理状态栏/键盘 Insets（statusBarsPadding 等）。
        GeometryReader { _ in
            ZStack {
                GlassBackground()
                Color.white.opacity(0.2)
                ComposeView()
            }
        }
        .ignoresSafeArea(.all)
    }
}
