import 'package:flutter_test/flutter_test.dart';
import 'package:side_swipe/main.dart';

void main() {
  testWidgets('Side-Swipe app smoke test', (WidgetTester tester) async {
    await tester.pumpWidget(const SideSwipeApp());
    expect(find.text('Side-Swipe'), findsWidgets);
  });
}
