/// Contact details used for the letter's sign-off and the PDF letterhead.
class UserProfile {
  const UserProfile({
    this.fullName = '',
    this.email = '',
    this.phone = '',
    this.location = '',
    this.website = '',
  });

  final String fullName;
  final String email;
  final String phone;
  final String location;
  final String website;

  bool get isEmpty =>
      fullName.isEmpty &&
      email.isEmpty &&
      phone.isEmpty &&
      location.isEmpty &&
      website.isEmpty;

  /// Contact line for the letterhead, e.g. "Sydney NSW · me@x.com · 0400 000 000".
  String get contactLine => [location, email, phone, website]
      .where((part) => part.trim().isNotEmpty)
      .join('  ·  ');

  UserProfile copyWith({
    String? fullName,
    String? email,
    String? phone,
    String? location,
    String? website,
  }) =>
      UserProfile(
        fullName: fullName ?? this.fullName,
        email: email ?? this.email,
        phone: phone ?? this.phone,
        location: location ?? this.location,
        website: website ?? this.website,
      );

  Map<String, String> toJson() => {
        'fullName': fullName,
        'email': email,
        'phone': phone,
        'location': location,
        'website': website,
      };

  factory UserProfile.fromJson(Map<String, dynamic> json) => UserProfile(
        fullName: json['fullName'] as String? ?? '',
        email: json['email'] as String? ?? '',
        phone: json['phone'] as String? ?? '',
        location: json['location'] as String? ?? '',
        website: json['website'] as String? ?? '',
      );
}
