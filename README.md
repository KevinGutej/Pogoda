<img width="566" height="971" alt="image568" src="https://github.com/user-attachments/assets/be95ca51-7c0d-4747-9ad2-ffb04b9e75c9" />
<img width="574" height="998" alt="image576" src="https://github.com/user-attachments/assets/c8968703-c889-43be-a6a1-71af8f14cdf7" />



LAB8
<img width="696" height="885" alt="image" src="https://github.com/user-attachments/assets/c3e538f0-c2fa-4432-ae1e-cc5f6c6d931a" />
<img width="712" height="882" alt="image" src="https://github.com/user-attachments/assets/da5e1e3c-63e4-4261-9080-f14af4d1f3a5" />
<img width="400" height="871" alt="image" src="https://github.com/user-attachments/assets/c1007b3d-72fc-4c31-b35a-478aa3336cf8" />
## Porównanie ilości kodu z konspektem 7

W konspekcie 7 pobranie pogody i rozebranie odpowiedzi zajmowało u mnie **47 linii** (cała funkcja `fetchWeatherFromApi` razem z obsługą błędów miała 77 linii). Wszystko robiłem ręcznie: sklejałem adres, kodowałem nazwę miasta przez `URLEncoder`, otwierałem `HttpURLConnection`, ustawiałem metodę GET i limity czasu, sprawdzałem kod odpowiedzi, czytałem strumień do tekstu, a potem wyciągałem każdą wartość z JSON-a osobno przez `getJSONObject`, `getDouble` i `getInt`.

Teraz samo zapytanie to **jedna linia**:

    WeatherService.api.getCurrentWeather(city = cityName, apiKey = apiKey)

Reszta to deklaracje, a nie logika:
- interfejs `WeatherApi` z adnotacjami `@GET` i `@Query` – ok. 9 linii,
- obiekt Retrofit z adresem bazowym i konwerterem – ok. 8 linii,
- klasy danych z `@Serializable`, które opisują tylko potrzebne pola odpowiedzi – ok. 20 linii.

Najważniejsza różnica nie jest nawet w liczbie linii, tylko w tym, że zniknął cały powtarzalny kod sieciowy, który w każdej aplikacji wygląda tak samo. Teraz tylko opisuję, co chcę pobrać i jak wygląda odpowiedź, a Retrofit i kotlinx.serialization robią resztę. Dzięki `ignoreUnknownKeys` nie muszę opisywać wszystkich pól z JSON-a, tylko te, których używam.

Obsługa błędów też jest prostsza: kod odpowiedzi odczytuję z wyjątku `HttpException` (404 – nie ma takiego miasta, 401 – zły klucz API), a brak internetu kończy się wyjątkiem `IOException`, tak samo jak wcześniej.


LAB9
<img width="611" height="955" alt="1798023903919_image" src="https://github.com/user-attachments/assets/fe2705a6-b3a4-4b02-ae08-ae1b13157bb7" />
<img width="375" height="845" alt="1798023918944_image" src="https://github.com/user-attachments/assets/84846b5f-2f5e-4cb0-8d7d-e9fc3dda1540" />
<img width="602" height="943" alt="1798023831280_image" src="https://github.com/user-attachments/assets/9d9da3a8-a7de-4100-8ab7-74db16350be7" />
<img width="444" height="878" alt="1798023793307_image" src="https://github.com/user-attachments/assets/63a90bb0-ebeb-4998-9bce-14776fe4c9a2" />
<img width="354" height="119" alt="1798023849401_image" src="https://github.com/user-attachments/assets/01d1b54d-7489-49bd-b0e9-9d379413dbb0" />
