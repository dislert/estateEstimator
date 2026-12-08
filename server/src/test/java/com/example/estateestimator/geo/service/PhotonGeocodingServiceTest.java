package com.example.estateestimator.geo.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.example.estateestimator.geo.dto.GeocodeSuggestion;

class PhotonGeocodingServiceTest {

    @Test
    void searchMapsPhotonFeatureToNormalizedSuggestion() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        RestClient client = builder.baseUrl("https://photon.test").build();
        PhotonGeocodingService service = new PhotonGeocodingService(client);

        server.expect(requestTo("https://photon.test/api/?q=Richmond&limit=5&lang=en"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {
                          "type": "FeatureCollection",
                          "features": [{
                            "type": "Feature",
                            "properties": {
                              "osm_id": 123456,
                              "osm_type": "W",
                              "name": "100 West Grace Street",
                              "street": "West Grace Street",
                              "housenumber": "100",
                              "city": "Richmond",
                              "district": "Monroe Ward",
                              "state": "Virginia",
                              "postcode": "23220",
                              "country": "United States",
                              "countrycode": "us"
                            },
                            "geometry": {
                              "type": "Point",
                              "coordinates": [-77.4538, 37.5481]
                            }
                          }]
                        }
                        """, MediaType.APPLICATION_JSON));

        List<GeocodeSuggestion> suggestions = service.search("Richmond", 5, "en");

        assertThat(suggestions).hasSize(1);
        GeocodeSuggestion suggestion = suggestions.getFirst();
        assertThat(suggestion.city()).isEqualTo("Richmond");
        assertThat(suggestion.district()).isEqualTo("Monroe Ward");
        assertThat(suggestion.zipCode()).isEqualTo("23220");
        assertThat(suggestion.countryCode()).isEqualTo("US");
        assertThat(suggestion.latitude()).isEqualTo(37.5481);
        assertThat(suggestion.longitude()).isEqualTo(-77.4538);
        assertThat(suggestion.label())
                .isEqualTo("100 West Grace Street, Richmond, Virginia 23220, United States");
        assertThat(suggestion.normalizedAddress())
                .isEqualTo("West Grace Street 100, Richmond, Virginia 23220, United States");
        server.verify();
    }

    @Test
    void reverseReturnsFirstFeature() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        RestClient client = builder.baseUrl("https://photon.test").build();
        PhotonGeocodingService service = new PhotonGeocodingService(client);

        server.expect(requestTo("https://photon.test/reverse?lat=37.5481&lon=-77.4538&lang=en"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {
                          "type": "FeatureCollection",
                          "features": [{
                            "type": "Feature",
                            "properties": {
                              "osm_id": 123456,
                              "osm_type": "W",
                              "street": "West Grace Street",
                              "housenumber": "100",
                              "city": "Richmond",
                              "state": "Virginia",
                              "postcode": "23220",
                              "country": "United States",
                              "countrycode": "US"
                            },
                            "geometry": {
                              "type": "Point",
                              "coordinates": [-77.4538, 37.5481]
                            }
                          }]
                        }
                        """, MediaType.APPLICATION_JSON));

        GeocodeSuggestion suggestion = service.reverse(37.5481, -77.4538, "en").orElseThrow();

        assertThat(suggestion.street()).isEqualTo("West Grace Street");
        assertThat(suggestion.houseNumber()).isEqualTo("100");
        assertThat(suggestion.latitude()).isEqualTo(37.5481);
        assertThat(suggestion.longitude()).isEqualTo(-77.4538);
        server.verify();
    }
}
